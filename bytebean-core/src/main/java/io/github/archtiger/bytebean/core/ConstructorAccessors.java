package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.RawConstructorInvoker;
import io.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import io.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.support.utils.AccessCapability;

import java.lang.reflect.Constructor;
import java.util.*;

/**
 * 构造器访问器集合，聚合目标类的全部可访问构造器，
 * 维护构造器对象 → 索引的映射并委托给底层 {@link RawConstructorInvoker} 执行实例化。
 * <p>
 * 构造器不涉及继承链路由，整个目标类共享一个底层 invoker；
 * 优先字节码生成策略，失败时自动回退 MethodHandle。
 * 使用按类的 {@link ClassValue} 缓存，条目随目标 Class 卸载回收，Class 存活期间复用同一实例。
 *
 * @author ZIJIDELU
 */
public final class ConstructorAccessors implements ConstructorInvoker {

    /**
     * 全局缓存，按目标类索引。ClassValue 条目随目标 Class 卸载回收；
     * Class 存活期间复用同一实例，不会因弱值被 GC 回收而反复重建。
     */
    private static final ClassValue<Holder<ConstructorAccessors>> CONSTRUCTOR_ACCESSORS_CACHE =
            new ClassValue<>() {
                @Override
                protected Holder<ConstructorAccessors> computeValue(Class<?> type) {
                    return build(type);
                }
            };

    /**
     * 底层构造器调用器，优先字节码实现，失败回退 MethodHandle。
     */
    private final RawConstructorInvoker constructorInvoker;

    /**
     * 反射构造器对象到索引的精确映射，键为 Constructor.equals 语义。
     */
    private final Map<Constructor<?>, Integer> constructorIndexes;

    /**
     * 参数个数到同参数量构造器槽位的只读映射，槽位按声明顺序（即索引升序）排列。
     * 构建期固化参数类型，使按参数类型查询不再克隆参数数组、也不随构造器总数线性增长。
     */
    private final Map<Integer, ConstructorSlot[]> slotsByArity;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     *
     * @param constructorInvoker 底层构造器调用器
     * @param constructorIndexes 反射构造器对象到索引的映射
     */
    private ConstructorAccessors(RawConstructorInvoker constructorInvoker,
                                 Map<Constructor<?>, Integer> constructorIndexes) {
        this.constructorInvoker = constructorInvoker;
        this.constructorIndexes = constructorIndexes;
        this.slotsByArity = buildSlotsByArity(constructorIndexes);
    }

    /**
     * 为目标类创建 ConstructorAccessors 实例（有缓存）。
     *
     * @param targetClass 目标类，不能为 null
     * @return ConstructorAccessors 实例；目标类无可访问构造器时返回空 Holder（Holder.empty()）
     */
    public static Holder<ConstructorAccessors> of(Class<?> targetClass) {
        return CONSTRUCTOR_ACCESSORS_CACHE.get(targetClass);
    }

    private static Holder<ConstructorAccessors> build(Class<?> targetClass) {
        final List<ConstructorAccessMeta> resolvedConstructors =
                ByteBeanMemberResolver.resolveConstructors(targetClass);
        final AccessCapability.Level level = AccessCapability.levelOf(targetClass);
        if (level == AccessCapability.Level.NONE) {
            return Holder.empty();
        }

        // 先按访问能力裁剪构造器再分配索引，索引保持连续；PRIVATE 声明类的构造器全部保留
        final List<ConstructorAccessMeta> constructors = resolvedConstructors.stream()
                .filter(meta -> AccessCapability.isUsable(meta.constructor()))
                .toList();
        if (constructors.isEmpty()) {
            return Holder.empty();
        }

        final Map<Constructor<?>, Integer> constructorIndexes = new LinkedHashMap<>(constructors.size());
        for (int i = 0; i < constructors.size(); i++) {
            constructorIndexes.put(constructors.get(i).constructor(), i);
        }
        final Map<Constructor<?>, Integer> indexes = Collections.unmodifiableMap(constructorIndexes);

        // 无私有访问权时直接用 publicLookup 句柄，不生成字节码
        if (level == AccessCapability.Level.PUBLIC_ONLY) {
            final ConstructorHandleInvoker publicInvoker = ConstructorHandleInvoker.tryOf(targetClass, true);
            return publicInvoker == null
                    ? Holder.empty()
                    : Holder.of(new ConstructorAccessors(publicInvoker, indexes));
        }

        final ConstructorByteCodeInvoker constructorByteCodeInvoker = ConstructorByteCodeInvoker.of(targetClass);
        if (constructorByteCodeInvoker != null) {
            return Holder.of(new ConstructorAccessors(constructorByteCodeInvoker, indexes));
        }

        // 句柄路径最终无法取得访问权时按 README 返回空 Holder，不泄漏访问异常。
        final ConstructorHandleInvoker constructorHandleInvoker = ConstructorHandleInvoker.tryOf(targetClass);
        return constructorHandleInvoker == null
                ? Holder.empty()
                : Holder.of(new ConstructorAccessors(constructorHandleInvoker, indexes));
    }

    /**
     * 单构造器查询槽位：参数类型数组与索引在构建期固化。
     *
     * @param parameterTypes 参数类型数组，按声明顺序
     * @param index          构造器索引
     */
    private record ConstructorSlot(Class<?>[] parameterTypes, int index) {
    }

    // 按参数个数分桶；constructorIndexes 的迭代顺序即索引顺序，故桶内槽位天然按索引升序
    private static Map<Integer, ConstructorSlot[]> buildSlotsByArity(Map<Constructor<?>, Integer> constructorIndexes) {
        final Map<Integer, List<ConstructorSlot>> building = new LinkedHashMap<>();
        for (Map.Entry<Constructor<?>, Integer> entry : constructorIndexes.entrySet()) {
            final Constructor<?> constructor = entry.getKey();
            building.computeIfAbsent(constructor.getParameterCount(), key -> new ArrayList<>(2))
                    .add(new ConstructorSlot(constructor.getParameterTypes(), entry.getValue()));
        }

        final Map<Integer, ConstructorSlot[]> slotsByArity = new LinkedHashMap<>(building.size() * 2);
        building.forEach((arity, slots) -> slotsByArity.put(arity, slots.toArray(new ConstructorSlot[0])));
        return Collections.unmodifiableMap(slotsByArity);
    }

    /**
     * 获取无参构造器索引，等价于 {@code indexOfParams(new Class<?>[0])}，省去调用方零长数组分配。
     * <p>
     * 0 参桶内每个构造器的参数类型数组必然为空，故直接取桶内首项。
     *
     * @return 无参构造器索引；不存在时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     */
    public int indexOfParams() {
        final ConstructorSlot[] slots = slotsByArity.get(0);
        return slots == null ? ExceptionCode.INVALID_INDEX : slots[0].index();
    }

    /**
     * 获取构造器索引
     *
     * @param paramTypes 构造器参数类型，非 null
     * @return 构造器索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException paramTypes 为 null
     */
    public int indexOfParams(Class<?>... paramTypes) {
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");

        final ConstructorSlot[] slots = slotsByArity.get(paramTypes.length);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (ConstructorSlot slot : slots) {
            if (Arrays.equals(paramTypes, slot.parameterTypes())) {
                return slot.index();
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按反射构造器对象（Constructor.equals）精确匹配统一索引。
     *
     * @param constructor 构造器对象，非 null
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException constructor 为 null
     */
    public int indexOfConstructor(Constructor<?> constructor) {
        Objects.requireNonNull(constructor, "constructor must not be null");
        final Integer index = constructorIndexes.get(constructor);
        return index == null ? ExceptionCode.INVALID_INDEX : index;
    }

    @Override
    public Object newInstance(int index, Object... args) {
        return constructorInvoker.newInstance(index, args);
    }

    @Override
    public Object newInstance() {
        return constructorInvoker.newInstance();
    }
}
