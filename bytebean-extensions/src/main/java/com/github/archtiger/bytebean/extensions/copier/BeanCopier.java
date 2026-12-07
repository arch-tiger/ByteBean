package com.github.archtiger.bytebean.extensions.copier;

import com.github.archtiger.bytebean.core.ConstructorAccessors;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.core.support.model.Holder;
import com.github.archtiger.bytebean.extensions.copier.internal.BeanCopierIdentifier;
import com.github.archtiger.bytebean.extensions.copier.internal.CopierResolver;
import com.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import com.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.util.Objects;
import java.util.function.BiFunction;

/**
 * Bean/Record 属性复制器门面，基于 bytebean-core 的索引化访问提供高性能对象复制。
 * <p>
 * 两个公开入口（docs/extensions/规范/BeanCopier设计规范.md 第 3 节）：
 * <ul>
 *   <li>{@link #copy(Object, Object)}：实例参数，仅 Bean 目标支持就地写；
 *       目标是 Record 时直接抛异常（Record 不可变、无 setter，无法就地写），
 *       引导调用方改用 {@link #copy(Object, Class)}。</li>
 *   <li>{@link #copy(Object, Class)}：Class 参数，自动创建目标实例 + 属性填充；
 *       Bean 目标调 public 无参构造器，Record 目标调规范构造器重建。</li>
 * </ul>
 * 统一语义契约：来源值 null <b>不覆盖</b>Bean 目标已有值；Record 重建场景缺失组件传 null；
 * 复制为<b>浅拷贝</b>：只搬运 getter 返回值引用，不克隆可变对象。
 * <p>
 * 实现说明：属性配对与计划执行收敛在 {@link CopierResolver}（一次解析、反复执行），
 * 本类仅负责入口校验、Bean 实例创建与按类型对缓存复制函数。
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
    private static final Cache<BeanCopierIdentifier, BiFunction<?, ?, ?>> BEAN_COPIER_CACHE =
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

        final BeanCopierIdentifier identifier = new BeanCopierIdentifier(origin.getClass(), targetClass);
        final BiFunction<O, T, T> copier = (BiFunction<O, T, T>) BEAN_COPIER_CACHE.get(identifier, CopierResolver::resolve);

        if (targetClass.isRecord()) {
            // Record 目标：复制函数内部会以规范构造器重建，lambda 不读 target 参数，传 null 占位。
            return copier.apply(origin, null);
        }

        // Bean 目标：先创建实例，再走就地写路径。
        final T instance = createBeanInstance(targetClass);
        return copier.apply(origin, instance);
    }

    /**
     * 实例参数入口：就地合并到已有 Bean 实例。
     * <p>
     * 按「来源是否 Record × 目标是否 Record」分派；目标是 Record 时直接抛异常——
     * Record 是 jls 8.10 定义的不可变类，组件字段 final、无 setter，无法就地写入。
     * 调用方应改用 {@link #copy(Object, Class)} 让 BeanCopier 走规范构造器重建路径。
     *
     * @param origin 来源对象，非 null
     * @param target 目标 Bean 实例，非 null
     * @param <O>    来源类型
     * @param <T>    目标类型
     * @return 返回原 target 实例（已就地写入）
     * @throws NullPointerException               origin 或 target 为 null
     * @throws IllegalArgumentException           target 是 Record 实例时抛出
     */
    @SuppressWarnings("unchecked")
    public static <O, T> T copy(O origin, T target) {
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

        final BeanCopierIdentifier identifier = new BeanCopierIdentifier(origin.getClass(), target.getClass());
        final BiFunction<O, T, T> copier = (BiFunction<O, T, T>) BEAN_COPIER_CACHE.get(identifier, CopierResolver::resolve);
        return copier.apply(origin, target);
    }

    /**
     * 创建 Bean 实例，调方目标必须有 public 无参构造器。
     * <p>
     * 依赖 core {@link ConstructorAccessors} 索引的无参构造器；查找失败时直接抛异常，
     * 不做反射绕过或其他静默降级——Fail Fast 比在热路径上炸要好。
     *
     * @param beanClass 目标 Bean 类
     * @param <T>       Bean 类型
     * @return 新建的 Bean 实例
     * @throws IllegalArgumentException 无 public 无参构造器时抛出
     */
    @SuppressWarnings("unchecked")
    private static <T> T createBeanInstance(Class<T> beanClass) {
        final Holder<ConstructorAccessors> holder = ConstructorAccessors.of(beanClass);
        if (!holder.nonEmpty()) {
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
        return (T) accessors.newInstance(noArgIndex);
    }

}
