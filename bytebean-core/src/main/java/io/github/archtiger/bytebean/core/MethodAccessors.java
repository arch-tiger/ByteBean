package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Method;
import java.util.*;

/**
 * 方法访问器集合，聚合目标类及其继承链上的全部可访问方法，
 * 维护统一索引空间并委托给对应声明类的 {@link RawMethodInvoker} 执行调用。
 * <p>
 * 调用方传入继承链统一索引，基础 invoker 只接受声明类内局部索引；
 * 本类在转发前完成「统一索引 → 声明类 + 局部索引」的转换。
 * 统一索引按声明类位打包：每个声明类占一个定宽段 {@code index = (seg << shift) | localIndex}，
 * 段号按子类在前的顺序分配，当前类占 0 号段且局部索引与统一索引相同，可直接转发当前类 invoker；
 * 其余索引以一次无符号右移取 invoker、一次按位与取局部索引，无需逐索引查两张路由数组。
 * <p>
 * 不可变：全部字段为 final，可安全跨线程共享。
 * 使用按类的单层弱引用 Caffeine 缓存：条目随目标 Class 卸载回收，回收后按需重建。
 *
 * @author archtiger
 */
public final class MethodAccessors implements MethodInvoker {

    /**
     * 全局缓存，按目标类索引。弱键弱值，不阻止目标 Class 卸载。
     */
    private static final Cache<Class<?>, Optional<MethodAccessors>> METHOD_ACCESSORS_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 按声明类段号排列的基础访问器数组，同一声明类的方法共享同一个 invoker 实例。
     */
    private final RawMethodInvoker[] invokers;

    /**
     * 统一索引低位宽度，取所有声明类局部索引最大值的二进制位数；局部索引占 {@code 1 << shift} 个槽位。
     */
    private final int shift;

    /**
     * 统一索引低位掩码，等于 {@code (1 << shift) - 1}，用于取出声明类局部索引。
     */
    private final int mask;

    /**
     * 0 号段专用 invoker（当前类有方法时即当前类 invoker），用固定偏移的 getfield 替代数组下标访问。
     */
    private final RawMethodInvoker primaryInvoker;

    /**
     * 当前类段的统一索引上界，等于 {@code 1 << shift}（当前类无方法时为 0）。
     * 段内未分配的槽位直接转发给当前类 invoker，由其分派校验拒绝。
     */
    private final int primaryLimit;

    /**
     * 反射方法对象到统一索引的精确映射，键为 Method.equals 语义。
     */
    private final Map<Method, Integer> methodIndexes;

    /**
     * 方法名到同名方法槽位的只读映射，槽位按统一索引升序排列，首元素即按名查询的首命中。
     * 槽位在构建期固化参数类型与返回类型，使按名 / 按签名查询不再回调反射、也不克隆参数数组。
     */
    private final Map<String, MethodSlot[]> slotsByName;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     *
     * @param invokers      按声明类段号排列的基础访问器数组
     * @param shift         统一索引低位宽度
     * @param primaryCount  当前类声明的方法数，为 0 时关闭 primary 快路径
     * @param methodIndexes 反射方法对象到统一索引的映射
     */
    private MethodAccessors(RawMethodInvoker[] invokers,
                            int shift,
                            int primaryCount,
                            Map<Method, Integer> methodIndexes) {
        this.invokers = invokers;
        this.shift = shift;
        this.mask = (1 << shift) - 1;
        this.primaryInvoker = invokers[0];
        this.primaryLimit = primaryCount > 0 ? (1 << shift) : 0;
        this.methodIndexes = methodIndexes;
        this.slotsByName = buildSlotsByName(methodIndexes);
    }

    /**
     * 为目标类创建 MethodAccessors 实例（有缓存）。
     * <p>
     * 某个声明类建立不了基础 invoker 时跳过该声明类的方法，其余成员仍可用且索引稳定不变。
     *
     * @param targetClass 目标类，不能为 null
     * @return MethodAccessors 实例；无可用方法时返回空 Optional（Optional.empty()）
     */
    public static Optional<MethodAccessors> of(Class<?> targetClass) {
        return METHOD_ACCESSORS_CACHE.get(targetClass, MethodAccessors::build);
    }

    private static Optional<MethodAccessors> build(Class<?> targetClass) {
        final MethodGroup methodGroup = MethodGroup.of(targetClass);
        if (!methodGroup.ok()) {
            return Optional.empty();
        }
        if (AccessCapability.levelOf(targetClass) == AccessCapability.Level.NONE) {
            return Optional.empty();
        }

        // 先按访问能力裁剪成员，PRIVATE 声明类的方法全部保留
        final List<MethodIdentify> resolved = methodGroup.methodAllList()
                .stream()
                .filter(identify -> AccessCapability.isUsable(identify.access().method()))
                .toList();
        if (resolved.isEmpty()) {
            return Optional.empty();
        }

        // 声明类建立不了基础 invoker 时跳过其方法，避免单个 JDK 声明类的失败拖垮整个访问器
        final Map<Class<?>, RawMethodInvoker> invokersByClass = new LinkedHashMap<>();
        final Map<Class<?>, Map<Method, Integer>> localIndexMaps = new LinkedHashMap<>();
        final List<MethodIdentify> methods = new ArrayList<>(resolved.size());
        int maxLocalCount = 0;
        for (MethodIdentify identify : resolved) {
            final Method method = identify.access().method();
            final Class<?> declaringClass = method.getDeclaringClass();
            if (!invokersByClass.containsKey(declaringClass)) {
                invokersByClass.put(declaringClass, invokerFor(declaringClass));
            }
            if (invokersByClass.get(declaringClass) == null) {
                continue;
            }
            final Map<Method, Integer> localIndexMap =
                    localIndexMaps.computeIfAbsent(declaringClass, MethodAccessors::createLocalIndexMap);
            if (!localIndexMap.containsKey(method)) {
                continue;
            }
            maxLocalCount = Math.max(maxLocalCount, localIndexMap.size());
            methods.add(identify);
        }
        if (methods.isEmpty()) {
            return Optional.empty();
        }
        final int methodCount = methods.size();

        // 段宽取所有声明类局部索引最大值的位数，保证 localIndex < (1 << shift)
        final int shift = 32 - Integer.numberOfLeadingZeros(maxLocalCount - 1);
        final List<RawMethodInvoker> invokerList = new ArrayList<>(invokersByClass.size());
        final Map<Class<?>, Integer> segmentByClass = new HashMap<>();
        final Map<Method, Integer> methodIndexes = new LinkedHashMap<>(methodCount);

        int primaryCount = 0;
        for (int i = 0; i < methodCount; i++) {
            final MethodAccessMeta access = methods.get(i).access();
            final Method method = access.method();
            final Class<?> declaringClass = method.getDeclaringClass();

            final int seg = segmentByClass.computeIfAbsent(declaringClass, declaring -> {
                invokerList.add(invokersByClass.get(declaring));
                return invokerList.size() - 1;
            });
            final int localIndex = localIndexMaps.get(declaringClass).get(method);
            methodIndexes.put(method, (seg << shift) | localIndex);

            if (declaringClass == targetClass) {
                primaryCount++;
            }
        }

        return Optional.of(new MethodAccessors(invokerList.toArray(new RawMethodInvoker[0]),
                shift, primaryCount, Collections.unmodifiableMap(methodIndexes)));
    }

    // 按 Method 对象为键建立声明类的局部索引映射；与基础 invoker 同源过滤，并按过滤后的位置重新编号
    private static Map<Method, Integer> createLocalIndexMap(Class<?> declaringClass) {
        // 与 public 模式字节码生成器同源：同取 usableLocalOf 的局部索引序
        final List<Method> methods = MethodGroup.usableLocalOf(declaringClass).methodAllList()
                .stream()
                .map(identify -> identify.access().method())
                .toList();

        final Map<Method, Integer> localIndexMap = new LinkedHashMap<>(methods.size());
        for (int i = 0; i < methods.size(); i++) {
            localIndexMap.put(methods.get(i), i);
        }
        return localIndexMap;
    }

    // 优先字节码，失败回退 MethodHandle：PRIVATE 声明类走 NESTMATE 模式，
    // PUBLIC_ONLY 声明类走 public 模式（只发射 public 可调用方法），失败再回退 publicLookup 句柄。
    // 拿不到 public 句柄时返回 null，由 of() 跳过该声明类的方法，不让单个 JDK 声明类拖垮整体构建
    private static RawMethodInvoker invokerFor(Class<?> declaringClass) {
        if (AccessCapability.levelOf(declaringClass) == AccessCapability.Level.PUBLIC_ONLY) {
            final RawMethodInvoker publicByteCode = MethodByteCodeInvoker.ofPublic(declaringClass);
            return Objects.requireNonNullElseGet(publicByteCode,
                    () -> MethodHandleInvoker.tryOf(declaringClass, true));
        }
        final RawMethodInvoker byteCodeInvoker = MethodByteCodeInvoker.of(declaringClass);
        return Objects.requireNonNullElseGet(byteCodeInvoker, () -> MethodHandleInvoker.of(declaringClass));
    }

    // 段号越界在聚合层抛统一异常；段内空洞交给基础 invoker 的分派校验拒绝，
    // 保证热路径只有一次移位、一次上界比较与一次按位与，不查逐索引路由数组
    private static IllegalArgumentException invalidMethodIndex(int index) {
        return new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
    }

    // ══════════════════════════════════════════════════════════════
    // 索引查询
    // ══════════════════════════════════════════════════════════════

    /**
     * 单方法查询槽位：参数类型数组、返回类型与统一索引在构建期固化。
     * 参数类型数组取自一次 {@code getParameterTypes()}，本类独占持有，查询期只读。
     *
     * @param parameterTypes 参数类型数组，按声明顺序
     * @param returnType     返回类型
     * @param index          统一索引
     */
    private record MethodSlot(Class<?>[] parameterTypes, Class<?> returnType, int index) {
    }

    // 按方法名归组；methodIndexes 的迭代顺序即统一索引顺序，故同名槽位天然按索引升序
    private static Map<String, MethodSlot[]> buildSlotsByName(Map<Method, Integer> methodIndexes) {
        final Map<String, List<MethodSlot>> building = new LinkedHashMap<>();
        for (Map.Entry<Method, Integer> entry : methodIndexes.entrySet()) {
            final Method method = entry.getKey();
            building.computeIfAbsent(method.getName(), key -> new ArrayList<>(2))
                    .add(new MethodSlot(method.getParameterTypes(), method.getReturnType(), entry.getValue()));
        }

        final Map<String, MethodSlot[]> slotsByName = new LinkedHashMap<>(building.size() * 2);
        building.forEach((name, slots) -> slotsByName.put(name, slots.toArray(new MethodSlot[0])));
        return Collections.unmodifiableMap(slotsByName);
    }

    /**
     * 按方法名与参数类型精确匹配统一索引。
     *
     * @param methodName 方法名，非 null
     * @param paramTypes 参数类型列表，非 null，按声明顺序精确匹配
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException methodName 或 paramTypes 为 null
     */
    public int indexOfNameAndParams(String methodName, Class<?>... paramTypes) {
        Objects.requireNonNull(methodName, "methodName must not be null");
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");

        final MethodSlot[] slots = slotsByName.get(methodName);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (MethodSlot slot : slots) {
            if (Arrays.equals(paramTypes, slot.parameterTypes())) {
                return slot.index();
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按方法名、返回类型与参数类型精确匹配统一索引。
     *
     * @param methodName 方法名，非 null
     * @param returnType 返回类型，非 null，按 Class 引用相等判定
     * @param paramTypes 参数类型列表，非 null，按声明顺序精确匹配
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException methodName、returnType 或 paramTypes 为 null
     */
    public int indexOfNameAndReturnType(String methodName, Class<?> returnType, Class<?>... paramTypes) {
        Objects.requireNonNull(methodName, "methodName must not be null");
        Objects.requireNonNull(returnType, "returnType must not be null");
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");

        final MethodSlot[] slots = slotsByName.get(methodName);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (MethodSlot slot : slots) {
            if (slot.returnType() == returnType && Arrays.equals(paramTypes, slot.parameterTypes())) {
                return slot.index();
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按方法名匹配统一索引，不约束参数类型与返回类型。
     * <p>
     * 命中统一索引顺序中首个同名方法；重载场景需精确匹配时改用
     * {@link #indexOfNameAndParams(String, Class...)}。
     *
     * @param methodName 方法名，非 null
     * @return 匹配的统一索引；未命中时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException methodName 为 null
     */
    public int indexOfName(String methodName) {
        Objects.requireNonNull(methodName, "methodName must not be null");

        final MethodSlot[] slots = slotsByName.get(methodName);
        return slots == null ? ExceptionCode.INVALID_INDEX : slots[0].index();
    }

    /**
     * 按反射方法对象（Method.equals）精确匹配统一索引。
     *
     * @param method 目标方法，非 null
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException method 为 null
     */
    public int indexOfMethod(Method method) {
        Objects.requireNonNull(method, "method must not be null");
        final Integer index = methodIndexes.get(method);
        return index == null ? ExceptionCode.INVALID_INDEX : index;
    }

    @Override
    public Object invoke(int index, Object instance, Object... args) {
        if (index < primaryLimit) {
            return primaryInvoker.invoke(index, instance, args);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invoke(index & mask, instance, args);
    }

    @Override
    public Object invoke0(int index, Object instance) {
        if (index < primaryLimit) {
            return primaryInvoker.invoke0(index, instance);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invoke0(index & mask, instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg0) {
        if (index < primaryLimit) {
            return primaryInvoker.invoke1(index, instance, arg0);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invoke1(index & mask, instance, arg0);
    }

    // 零参定长入口一次性映射到基础层零参入口：不走公开接口默认方法 → 本类变长入口的二次路径，
    // 基础层零参入口为 RawMethodInvoker 的 default，共享零长数组，调用点不分配参数数组
    @Override
    public int intInvoke(int index, Object instance) {
        if (index < primaryLimit) {
            return primaryInvoker.intInvoke(index, instance);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].intInvoke(index & mask, instance);
    }

    @Override
    public long longInvoke(int index, Object instance) {
        if (index < primaryLimit) {
            return primaryInvoker.longInvoke(index, instance);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].longInvoke(index & mask, instance);
    }

    @Override
    public float floatInvoke(int index, Object instance) {
        if (index < primaryLimit) {
            return primaryInvoker.floatInvoke(index, instance);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].floatInvoke(index & mask, instance);
    }

    @Override
    public double doubleInvoke(int index, Object instance) {
        if (index < primaryLimit) {
            return primaryInvoker.doubleInvoke(index, instance);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].doubleInvoke(index & mask, instance);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance) {
        if (index < primaryLimit) {
            return primaryInvoker.booleanInvoke(index, instance);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].booleanInvoke(index & mask, instance);
    }

    @Override
    public byte byteInvoke(int index, Object instance) {
        if (index < primaryLimit) {
            return primaryInvoker.byteInvoke(index, instance);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].byteInvoke(index & mask, instance);
    }

    @Override
    public short shortInvoke(int index, Object instance) {
        if (index < primaryLimit) {
            return primaryInvoker.shortInvoke(index, instance);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].shortInvoke(index & mask, instance);
    }

    @Override
    public char charInvoke(int index, Object instance) {
        if (index < primaryLimit) {
            return primaryInvoker.charInvoke(index, instance);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].charInvoke(index & mask, instance);
    }

    @Override
    public int intInvoke(int index, Object instance, Object... args) {
        if (index < primaryLimit) {
            return primaryInvoker.intInvoke(index, instance, args);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].intInvoke(index & mask, instance, args);
    }

    @Override
    public long longInvoke(int index, Object instance, Object... args) {
        if (index < primaryLimit) {
            return primaryInvoker.longInvoke(index, instance, args);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].longInvoke(index & mask, instance, args);
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... args) {
        if (index < primaryLimit) {
            return primaryInvoker.floatInvoke(index, instance, args);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].floatInvoke(index & mask, instance, args);
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... args) {
        if (index < primaryLimit) {
            return primaryInvoker.doubleInvoke(index, instance, args);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].doubleInvoke(index & mask, instance, args);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... args) {
        if (index < primaryLimit) {
            return primaryInvoker.booleanInvoke(index, instance, args);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].booleanInvoke(index & mask, instance, args);
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... args) {
        if (index < primaryLimit) {
            return primaryInvoker.byteInvoke(index, instance, args);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].byteInvoke(index & mask, instance, args);
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... args) {
        if (index < primaryLimit) {
            return primaryInvoker.shortInvoke(index, instance, args);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].shortInvoke(index & mask, instance, args);
    }

    @Override
    public char charInvoke(int index, Object instance, Object... args) {
        if (index < primaryLimit) {
            return primaryInvoker.charInvoke(index, instance, args);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].charInvoke(index & mask, instance, args);
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg0) {
        if (index < primaryLimit) {
            return primaryInvoker.invokeInt1(index, instance, arg0);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invokeInt1(index & mask, instance, arg0);
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg0) {
        if (index < primaryLimit) {
            return primaryInvoker.invokeLong1(index, instance, arg0);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invokeLong1(index & mask, instance, arg0);
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg0) {
        if (index < primaryLimit) {
            return primaryInvoker.invokeFloat1(index, instance, arg0);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invokeFloat1(index & mask, instance, arg0);
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg0) {
        if (index < primaryLimit) {
            return primaryInvoker.invokeDouble1(index, instance, arg0);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invokeDouble1(index & mask, instance, arg0);
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg0) {
        if (index < primaryLimit) {
            return primaryInvoker.invokeBoolean1(index, instance, arg0);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invokeBoolean1(index & mask, instance, arg0);
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg0) {
        if (index < primaryLimit) {
            return primaryInvoker.invokeByte1(index, instance, arg0);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invokeByte1(index & mask, instance, arg0);
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg0) {
        if (index < primaryLimit) {
            return primaryInvoker.invokeShort1(index, instance, arg0);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invokeShort1(index & mask, instance, arg0);
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg0) {
        if (index < primaryLimit) {
            return primaryInvoker.invokeChar1(index, instance, arg0);
        }
        int seg = index >>> shift;
        if (seg >= invokers.length) {
            throw invalidMethodIndex(index);
        }
        return invokers[seg].invokeChar1(index & mask, instance, arg0);
    }

}