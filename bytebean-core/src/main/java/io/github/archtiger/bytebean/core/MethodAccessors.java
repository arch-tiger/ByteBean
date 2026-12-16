package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import io.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.model.MethodAccessMeta;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.support.utils.AccessCapability;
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
 * 统一索引按声明类分组（子类在前），当前类方法占前缀段且局部索引与统一索引相同，
 * 可直接转发当前类 invoker；其余索引经 {@link Method} 键映射的局部索引转发。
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
    private static final Cache<Class<?>, Holder<MethodAccessors>> METHOD_ACCESSORS_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 按声明类路由的基础访问器数组，同一声明类的方法共享同一个 invoker 实例。
     */
    private final RawMethodInvoker[] methodInvokers;

    /**
     * 声明方法总数，等于 methodInvokers.length，缓存以避免每次 arraylength。
     */
    private final int totalCount;

    /**
     * 当前类（primary 段）专用 invoker，用固定偏移的 getfield 替代 methodInvokers[0] 的 aaload。
     */
    private final RawMethodInvoker primaryInvoker;

    /**
     * primary 前缀段的统一索引上界，构造期由 primaryCount 折叠三态而来：
     * 全 primary 时等于 totalCount，全继承时为 0，混合时为当前类方法数。
     * 热路径只需与它做一次比较，不依赖 JIT 对布尔标记的常量传播。
     */
    private final int primaryLimit;

    /**
     * 全部方法均由当前类声明（primaryLimit == totalCount），热路径跳过 isPrimaryIndex 直接转发。
     * 越界索引由基础 invoker 以同一消息前缀抛出，异常行为不变。
     */
    private final boolean directPrimary;

    /**
     * 统一索引对应的声明类内局部索引数组。
     */
    private final int[] localIndexes;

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
     * 统一索引对应的方法名数组，供 {@link #memberNameOf(int)} 反查；只存名称，不持有 {@code Method} 引用。
     */
    private final String[] memberNames;

    /**
     * 统一索引对应的方法参数个数，供调用入口在执行前校验实参数量。
     */
    private final int[] parameterCounts;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     *
     * @param methodInvokers  按声明类路由的基础访问器数组
     * @param primaryCount    当前类声明的方法数，折叠为 primary 前缀段上界
     * @param localIndexes    声明类内局部索引数组
     * @param methodIndexes   反射方法对象到统一索引的映射
     * @param memberNames     统一索引对应的方法名数组
     * @param parameterCounts 统一索引对应的方法参数个数
     */
    private MethodAccessors(RawMethodInvoker[] methodInvokers,
                            int primaryCount,
                            int[] localIndexes,
                            Map<Method, Integer> methodIndexes,
                            String[] memberNames,
                            int[] parameterCounts) {
        this.methodInvokers = methodInvokers;
        this.totalCount = methodInvokers.length;
        this.primaryInvoker = methodInvokers[0];
        this.primaryLimit = primaryCount;
        this.directPrimary = primaryCount == this.totalCount;
        this.localIndexes = localIndexes;
        this.methodIndexes = methodIndexes;
        this.memberNames = memberNames;
        this.parameterCounts = parameterCounts;
        this.slotsByName = buildSlotsByName(methodIndexes);
    }

    /**
     * 为目标类创建 MethodAccessors 实例（有缓存）。
     * <p>
     * 某个声明类建立不了基础 invoker 时跳过该声明类的方法，其余成员仍可用且索引保持连续。
     *
     * @param targetClass 目标类，不能为 null
     * @return MethodAccessors 实例；无可用方法时返回空 Holder（Holder.empty()）
     */
    public static Holder<MethodAccessors> of(Class<?> targetClass) {
        return METHOD_ACCESSORS_CACHE.get(targetClass, MethodAccessors::build);
    }

    private static Holder<MethodAccessors> build(Class<?> targetClass) {
        final MethodGroup methodGroup = MethodGroup.of(targetClass);
        if (!methodGroup.ok()) {
            return Holder.empty();
        }
        if (AccessCapability.levelOf(targetClass) == AccessCapability.Level.NONE) {
            return Holder.empty();
        }

        // 先按访问能力裁剪成员再分配统一索引，索引保持连续；PRIVATE 声明类的方法全部保留
        final List<MethodIdentify> resolved = methodGroup.methodAllList()
                .stream()
                .filter(identify -> AccessCapability.isUsable(identify.access().method()))
                .toList();
        if (resolved.isEmpty()) {
            return Holder.empty();
        }

        // 声明类建立不了基础 invoker 时跳过其方法，避免单个 JDK 声明类的失败拖垮整个访问器
        final Map<Class<?>, RawMethodInvoker> invokersByClass = new LinkedHashMap<>();
        final Map<Class<?>, Map<Method, Integer>> localIndexMaps = new LinkedHashMap<>();
        final List<MethodIdentify> methods = new ArrayList<>(resolved.size());
        for (MethodIdentify identify : resolved) {
            final Method method = identify.access().method();
            final Class<?> declaringClass = method.getDeclaringClass();
            if (!invokersByClass.containsKey(declaringClass)) {
                invokersByClass.put(declaringClass, invokerFor(declaringClass));
            }
            if (invokersByClass.get(declaringClass) == null) {
                continue;
            }
            if (!localIndexMaps.computeIfAbsent(declaringClass, MethodAccessors::createLocalIndexMap)
                    .containsKey(method)) {
                continue;
            }
            methods.add(identify);
        }
        if (methods.isEmpty()) {
            return Holder.empty();
        }
        final int methodCount = methods.size();

        int primaryCount = 0;
        for (MethodIdentify identify : methods) {
            if (identify.access().method().getDeclaringClass() != targetClass) {
                break;
            }
            primaryCount++;
        }
        final RawMethodInvoker[] methodInvokers = new RawMethodInvoker[methodCount];
        final int[] localIndexes = new int[methodCount];
        final String[] memberNames = new String[methodCount];
        final int[] parameterCounts = new int[methodCount];
        final Map<Method, Integer> methodIndexes = new LinkedHashMap<>(methodCount);

        for (int i = 0; i < methodCount; i++) {
            final MethodAccessMeta access = methods.get(i).access();
            final Method method = access.method();
            final Class<?> declaringClass = method.getDeclaringClass();

            methodInvokers[i] = invokersByClass.get(declaringClass);
            localIndexes[i] = localIndexMaps.get(declaringClass).get(method);
            memberNames[i] = method.getName();
            parameterCounts[i] = method.getParameterCount();
            methodIndexes.put(method, i);
        }

        return Holder.of(new MethodAccessors(methodInvokers, primaryCount,
                localIndexes, Collections.unmodifiableMap(methodIndexes), memberNames, parameterCounts));
    }

    // 按 Method 对象为键建立声明类的局部索引映射；与基础 invoker 同源过滤，并按过滤后的位置重新编号
    private static Map<Method, Integer> createLocalIndexMap(Class<?> declaringClass) {
        final List<Method> methods = MethodGroup.localOf(declaringClass).methodAllList()
                .stream()
                .map(identify -> identify.access().method())
                .filter(AccessCapability::isUsable)
                .toList();

        final Map<Method, Integer> localIndexMap = new LinkedHashMap<>(methods.size());
        for (int i = 0; i < methods.size(); i++) {
            localIndexMap.put(methods.get(i), i);
        }
        return localIndexMap;
    }

    // 优先字节码，失败回退 MethodHandle；无私有访问权时直接用 publicLookup 句柄，不生成字节码。
    // 拿不到 public 句柄时返回 null，由 of() 跳过该声明类的方法，不让单个 JDK 声明类拖垮整体构建
    private static RawMethodInvoker invokerFor(Class<?> declaringClass) {
        if (AccessCapability.levelOf(declaringClass) == AccessCapability.Level.PUBLIC_ONLY) {
            return MethodHandleInvoker.tryOf(declaringClass, true);
        }
        final RawMethodInvoker byteCodeInvoker = MethodByteCodeInvoker.of(declaringClass);
        return Objects.requireNonNullElseGet(byteCodeInvoker, () -> MethodHandleInvoker.of(declaringClass));
    }

    // 仅 directPrimary 为 false 时进入：上界检查保护自身路由数组访问，totalCount 缓存避免每次 arraylength；
    // 三态折叠为与 primaryLimit 的单次比较，负数索引恒落在 primary 分支，由基础 invoker 的索引校验兜底
    private boolean isPrimaryIndex(int index) {
        if (index >= totalCount) {
            throw invalidMethodIndex(index);
        }
        return index < primaryLimit;
    }

    // 异常构造走冷路径，保持 isPrimaryIndex 体积稳定可内联
    private static IllegalArgumentException invalidMethodIndex(int index) {
        return new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
    }

    /**
     * 调用前校验统一索引与实参个数，使两条基础实现路径对外给出同一异常。
     * <p>
     * 索引校验先于实参计数：越界索引统一为 {@code Invalid method index}，
     * 数量不符统一为 {@code wrong number of arguments: <实际> expected: <期望>}。
     *
     * @param index       统一索引
     * @param actualCount 实际实参个数，{@code null} 参数数组按 0 计
     */
    private void checkArgumentCount(int index, int actualCount) {
        if (index < 0 || index >= parameterCounts.length) {
            throw invalidMethodIndex(index);
        }
        final int expectedCount = parameterCounts[index];
        if (actualCount != expectedCount) {
            throw new IllegalArgumentException(MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX
                    + actualCount + MessagePrefixes.ARG_COUNT_EXPECTED_INFIX + expectedCount);
        }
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
     * 返回统一索引对应的方法名，与 {@link #indexOfName(String)} 互逆。
     * <p>
     * 供调用方把索引空间转成「名称 → 索引」表，无需再反射遍历成员。
     *
     * @param index 统一索引，须在 [0, 方法总数) 内
     * @return 该索引上的方法名
     * @throws IllegalArgumentException 索引越界
     */
    public String memberNameOf(int index) {
        if (index < 0 || index >= memberNames.length) {
            throw invalidMethodIndex(index);
        }
        return memberNames[index];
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
        checkArgumentCount(index, args == null ? 0 : args.length);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invoke(index, instance, args);
        }
        return methodInvokers[index].invoke(localIndexes[index], instance, args);
    }

    @Override
    public Object invoke(int index, Object instance) {
        checkArgumentCount(index, 0);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invoke(index, instance);
        }
        return methodInvokers[index].invoke(localIndexes[index], instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg0) {
        checkArgumentCount(index, 1);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invoke1(index, instance, arg0);
        }
        return methodInvokers[index].invoke1(localIndexes[index], instance, arg0);
    }

    // 零参定长入口一次性映射到基础层零参入口：不走公开接口默认方法 → 本类变长入口的二次路径，
    // 基础层由 AbstractRawMethodInvoker 共享零长数组，调用点不分配参数数组
    @Override
    public int intInvoke(int index, Object instance) {
        checkArgumentCount(index, 0);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.intInvoke(index, instance);
        }
        return methodInvokers[index].intInvoke(localIndexes[index], instance);
    }

    @Override
    public long longInvoke(int index, Object instance) {
        checkArgumentCount(index, 0);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.longInvoke(index, instance);
        }
        return methodInvokers[index].longInvoke(localIndexes[index], instance);
    }

    @Override
    public float floatInvoke(int index, Object instance) {
        checkArgumentCount(index, 0);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.floatInvoke(index, instance);
        }
        return methodInvokers[index].floatInvoke(localIndexes[index], instance);
    }

    @Override
    public double doubleInvoke(int index, Object instance) {
        checkArgumentCount(index, 0);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.doubleInvoke(index, instance);
        }
        return methodInvokers[index].doubleInvoke(localIndexes[index], instance);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance) {
        checkArgumentCount(index, 0);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.booleanInvoke(index, instance);
        }
        return methodInvokers[index].booleanInvoke(localIndexes[index], instance);
    }

    @Override
    public byte byteInvoke(int index, Object instance) {
        checkArgumentCount(index, 0);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.byteInvoke(index, instance);
        }
        return methodInvokers[index].byteInvoke(localIndexes[index], instance);
    }

    @Override
    public short shortInvoke(int index, Object instance) {
        checkArgumentCount(index, 0);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.shortInvoke(index, instance);
        }
        return methodInvokers[index].shortInvoke(localIndexes[index], instance);
    }

    @Override
    public char charInvoke(int index, Object instance) {
        checkArgumentCount(index, 0);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.charInvoke(index, instance);
        }
        return methodInvokers[index].charInvoke(localIndexes[index], instance);
    }

    @Override
    public int intInvoke(int index, Object instance, Object... args) {
        checkArgumentCount(index, args == null ? 0 : args.length);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.intInvoke(index, instance, args);
        }
        return methodInvokers[index].intInvoke(localIndexes[index], instance, args);
    }

    @Override
    public long longInvoke(int index, Object instance, Object... args) {
        checkArgumentCount(index, args == null ? 0 : args.length);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.longInvoke(index, instance, args);
        }
        return methodInvokers[index].longInvoke(localIndexes[index], instance, args);
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... args) {
        checkArgumentCount(index, args == null ? 0 : args.length);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.floatInvoke(index, instance, args);
        }
        return methodInvokers[index].floatInvoke(localIndexes[index], instance, args);
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... args) {
        checkArgumentCount(index, args == null ? 0 : args.length);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.doubleInvoke(index, instance, args);
        }
        return methodInvokers[index].doubleInvoke(localIndexes[index], instance, args);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... args) {
        checkArgumentCount(index, args == null ? 0 : args.length);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.booleanInvoke(index, instance, args);
        }
        return methodInvokers[index].booleanInvoke(localIndexes[index], instance, args);
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... args) {
        checkArgumentCount(index, args == null ? 0 : args.length);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.byteInvoke(index, instance, args);
        }
        return methodInvokers[index].byteInvoke(localIndexes[index], instance, args);
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... args) {
        checkArgumentCount(index, args == null ? 0 : args.length);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.shortInvoke(index, instance, args);
        }
        return methodInvokers[index].shortInvoke(localIndexes[index], instance, args);
    }

    @Override
    public char charInvoke(int index, Object instance, Object... args) {
        checkArgumentCount(index, args == null ? 0 : args.length);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.charInvoke(index, instance, args);
        }
        return methodInvokers[index].charInvoke(localIndexes[index], instance, args);
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg0) {
        checkArgumentCount(index, 1);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invokeInt1(index, instance, arg0);
        }
        return methodInvokers[index].invokeInt1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg0) {
        checkArgumentCount(index, 1);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invokeLong1(index, instance, arg0);
        }
        return methodInvokers[index].invokeLong1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg0) {
        checkArgumentCount(index, 1);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invokeFloat1(index, instance, arg0);
        }
        return methodInvokers[index].invokeFloat1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg0) {
        checkArgumentCount(index, 1);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invokeDouble1(index, instance, arg0);
        }
        return methodInvokers[index].invokeDouble1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg0) {
        checkArgumentCount(index, 1);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invokeBoolean1(index, instance, arg0);
        }
        return methodInvokers[index].invokeBoolean1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg0) {
        checkArgumentCount(index, 1);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invokeByte1(index, instance, arg0);
        }
        return methodInvokers[index].invokeByte1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg0) {
        checkArgumentCount(index, 1);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invokeShort1(index, instance, arg0);
        }
        return methodInvokers[index].invokeShort1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg0) {
        checkArgumentCount(index, 1);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invokeChar1(index, instance, arg0);
        }
        return methodInvokers[index].invokeChar1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg0, Object arg1) {
        checkArgumentCount(index, 2);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invoke2(index, instance, arg0, arg1);
        }
        return methodInvokers[index].invoke2(localIndexes[index], instance, arg0, arg1);
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg0, Object arg1, Object arg2) {
        checkArgumentCount(index, 3);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invoke3(index, instance, arg0, arg1, arg2);
        }
        return methodInvokers[index].invoke3(localIndexes[index], instance, arg0, arg1, arg2);
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg0, Object arg1, Object arg2, Object arg3) {
        checkArgumentCount(index, 4);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invoke4(index, instance, arg0, arg1, arg2, arg3);
        }
        return methodInvokers[index].invoke4(localIndexes[index], instance, arg0, arg1, arg2, arg3);
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg0, Object arg1, Object arg2, Object arg3, Object arg4) {
        checkArgumentCount(index, 5);
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.invoke5(index, instance, arg0, arg1, arg2, arg3, arg4);
        }
        return methodInvokers[index].invoke5(localIndexes[index], instance, arg0, arg1, arg2, arg3, arg4);
    }
}