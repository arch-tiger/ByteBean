package com.github.archtiger.bytebean.extensions.copier;

import com.github.archtiger.bytebean.core.ConstructorAccessors;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.core.support.model.Holder;
import com.github.archtiger.bytebean.extensions.copier.internal.CopyFunction;
import com.github.archtiger.bytebean.extensions.copier.internal.CopyKey;
import com.github.archtiger.bytebean.extensions.copier.internal.CopyResolver;
import com.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import com.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.util.Objects;

/**
 * Bean/Record 属性复制器门面，基于 bytebean-core 的索引化访问提供高性能对象复制。
 * <p>
 * 两个公开入口（docs/extensions/规范/BeanCopier设计规范.md 第 3 节）：
 * <ul>
 *   <li>{@link #copy(Object, Class)}：创建入口，自动创建目标实例 + 属性填充；
 *       Bean 目标调 public 无参构造器，Record 目标调规范构造器重建，
 *       四种复制模型（Bean/Record 来源 × Bean/Record 目标）全部覆盖。</li>
 *   <li>{@link #copyInto(Object, Object)}：就地写入口，写入已有 Bean 实例并原样返回；
 *       Record 目标（jls 8.10 定义的不可变类，无 setter）直接抛异常，
 *       引导调用方改用创建入口重建新实例。</li>
 * </ul>
 * 统一语义契约：来源值 null <b>不覆盖</b>Bean 目标已有值；Record 重建场景缺失组件传 null；
 * 复制为<b>浅拷贝</b>：只搬运 getter 返回值引用，不克隆可变对象。
 * <p>
 * 实现说明：属性配对与计划执行收敛在 {@link CopyResolver}（一次解析、反复执行），
 * 本类负责入口校验与执行计划缓存。
 *
 * @author ZIJIDELU
 */
public final class BeanCopier {

    /**
     * 复制函数缓存，按来源/目标类型组合索引。
     * <p>
     * 键是每次调用新建的 Record，而 Caffeine 的 weakKeys() 使用引用相等，
     * 会导致缓存永远无法命中，因此这里只使用 weakValues()。
     * 复制函数被回收时对应条目会被移除，从而释放键中的 Class 引用。
     */
    private static final Cache<CopyKey, CopyFunction<?, ?>> BEAN_COPIER_CACHE =
            Caffeine.newBuilder()
                    .weakValues()
                    .build();

    private BeanCopier() {
        // 工具类不允许实例化。
    }

    /**
     * Class 参数入口：自动创建目标实例 + 属性填充。
     * <p>
     * 目标 Bean：调用 public 无参构造器创建，然后 setter 填充；
     * 目标 Record：调用规范构造器重建新实例（jls 8.10，按组件类型序列精确匹配）。
     * <p>
     * 同一类型对仅在首次调用时解析执行计划，后续调用命中缓存的复制函数。
     *
     * @param origin      来源对象，非 null
     * @param targetClass 目标类型，非 null
     * @param <O>         来源类型
     * @param <T>         目标类型
     * @return 新建并填充好的目标实例（Bean 和 Record 均为新实例）
     * @throws NullPointerException          origin 或 targetClass 为 null
     * @throws IllegalArgumentException      Bean 目标无 public 无参构造器时抛出
     */
    @SuppressWarnings("unchecked")
    public static <O, T> T copy(O origin, Class<T> targetClass) {
        Objects.requireNonNull(origin, "origin must not be null");
        Objects.requireNonNull(targetClass, "targetClass must not be null");

        final CopyFunction<O, T> plan = resolveCopier(origin.getClass(), targetClass);

        if (targetClass.isRecord()) {
            // Record 目标：复制函数内部会以规范构造器重建，lambda 不读 target 参数，传 null 占位。
            return plan.copy(origin, null);
        }

        // Bean 目标：先创建实例，再走就地写路径。
        final NoArgConstructor constructor = resolveNoArgConstructor(targetClass);
        return plan.copy(origin, (T) constructor.accessors().newInstance(constructor.constructorIndex()));
    }

    /**
     * 实例参数入口：就地写入已有 Bean 实例。
     * <p>
     * 契约是「写入并入参的那个 target、返回同一个引用」，不创建新对象，因此只适用于可变 Bean 目标。
     * 目标是 Record 时直接抛异常——Record 是 jls 8.10 定义的不可变类，组件字段 final、无 setter，
     * 无法就地写入；Record 目标的复制只能走创建入口 {@link #copy(Object, Class)} 的规范构造器重建路径。
     *
     * @param origin 来源对象，非 null
     * @param target 目标 Bean 实例，非 null，且不得是 Record 实例
     * @param <O>    来源类型
     * @param <T>    目标类型
     * @return 返回原 target 实例（已就地写入）
     * @throws NullPointerException               origin 或 target 为 null
     * @throws IllegalArgumentException           target 是 Record 实例时抛出
     */
    public static <O, T> T copyInto(O origin, T target) {
        Objects.requireNonNull(origin, "origin must not be null");
        Objects.requireNonNull(target, "target must not be null");

        // 入口拦截 Record 目标：Record 不可变、无 setter，签名契约"就地写"无法兑现，
        // Fail Fast——开发期暴露，错误消息引导改用 Class 入口。
        if (target.getClass().isRecord()) {
            throw new IllegalArgumentException(
                    "Cannot copy in-place to Record target " + target.getClass().getName()
                            + ". Record is immutable and has no setter. "
                            + "Use BeanCopier.copy(origin, " + target.getClass().getSimpleName() + ".class) to create a new instance.");
        }

        final CopyFunction<O, T> plan = resolveCopier(origin.getClass(), target.getClass());
        return plan.copy(origin, target);
    }

    /**
     * 按类型对查询缓存的执行计划，未命中时由 {@link CopyResolver} 解析。
     *
     * @param originClass 来源类型
     * @param targetClass 目标类型
     * @param <O>         来源类型
     * @param <T>         目标类型
     * @return 复制函数
     */
    @SuppressWarnings("unchecked")
    private static <O, T> CopyFunction<O, T> resolveCopier(Class<?> originClass, Class<?> targetClass) {
        final CopyKey key = new CopyKey(originClass, targetClass);
        return (CopyFunction<O, T>) BEAN_COPIER_CACHE.get(key, CopyResolver::resolve);
    }

    /**
     * 解析 Bean 的 public 无参构造器，供 Bean 目标创建路径使用。
     * <p>
     * 依赖 core {@link ConstructorAccessors} 索引的无参构造器；查找失败时直接抛异常，
     * 不做反射绕过或其他静默降级——Fail Fast 比在热路径上炸要好。
     *
     * @param beanClass 目标 Bean 类
     * @param <T>       Bean 类型
     * @return 构造器访问器与无参构造器索引
     * @throws IllegalArgumentException 无 public 无参构造器时抛出
     */
    private static <T> NoArgConstructor resolveNoArgConstructor(Class<T> beanClass) {
        final Holder<ConstructorAccessors> holder = ConstructorAccessors.of(beanClass);
        if (holder.isEmpty()) {
            throw new IllegalArgumentException(
                    "Cannot create instance of " + beanClass.getName() + ": no accessible constructor found.");
        }
        final ConstructorAccessors accessors = holder.value();
        final int noArgIndex = accessors.getConstructorIndex(new Class<?>[0]);
        if (noArgIndex == ExceptionCode.INVALID_INDEX) {
            throw new IllegalArgumentException(
                    "Cannot create instance of " + beanClass.getName()
                            + ": no public no-arg constructor. Bean target requires a public no-arg constructor for auto-creation.");
        }
        return new NoArgConstructor(accessors, noArgIndex);
    }

    /**
     * Bean 无参构造器解析结果。
     * <p>
     * 在构建复制器时解析一次，热路径只做索引化调用，避免重复查找。
     *
     * @param accessors        构造器访问器
     * @param constructorIndex 无参构造器索引
     */
    private record NoArgConstructor(ConstructorAccessors accessors, int constructorIndex) {
    }

}
