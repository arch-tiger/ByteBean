package io.github.archtiger.bytebean.extensions.copier;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.ReflectUtil;
import io.github.archtiger.bytebean.extensions.copier.internal.ConverterLookup;
import io.github.archtiger.bytebean.extensions.copier.internal.CopyFunction;
import io.github.archtiger.bytebean.extensions.copier.internal.CopyKey;
import io.github.archtiger.bytebean.extensions.copier.internal.CopyResolver;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Bean/Record 属性复制器门面，基于 bytebean-core 的索引化访问提供高性能对象复制。
 * <p>
 * 四个公开入口：
 * <ul>
 *   <li>{@link #copy(Object, Class)}：创建入口，自动创建目标实例 + 属性填充；
 *       Bean 目标调 public 无参构造器，Record 目标调 public 规范构造器重建。</li>
 *   <li>{@link #copyInto(Object, Object)}：就地写入口，写入已有 Bean 实例并原样返回；
 *       Record 目标直接抛异常，引导调用方改用创建入口重建新实例。</li>
 *   <li>{@link #copy(Object, Class, ConverterRegistry)}：带类型转换器的创建入口。</li>
 *   <li>{@link #copyInto(Object, Object, ConverterRegistry)}：带类型转换器的就地写入口。</li>
 * </ul>
 * 统一语义契约：来源值 null <b>不覆盖</b>Bean 目标已有值；Record 重建场景缺失组件传 null；
 * 复制为<b>浅拷贝</b>：只搬运 getter 返回值引用，不克隆可变对象。
 * <p>
 * 设计说明：四个入口共用同一份按类型对索引的计划缓存（强键 + 弱值）。配对结果与 registry 无关——
 * lambda 把 registry 作为运行期参数，执行时按当次配置查表，因此新增注册对下一次调用立即生效，
 * 不同 registry 也不会串场。
 * <p>
 * 实现说明：属性配对与计划执行收敛在 {@code CopyPlanBuilder}，
 * {@link CopyResolver} 负责模型判定与分派；本类负责入口校验、registry 规范化与计划查询。
 *
 * @author ZIJIDELU
 */
public final class BeanCopier {

    /**
     * 就地写计划缓存，按来源/目标类型组合索引，两个就地写入口共用。
     * <p>
     * 强键 + 弱值：{@link CopyKey} 按类相等比较，同一类型对跨调用命中同一计划；
     * 值只被弱引用，计划不常用时可随 GC 回收，回收后按需重建。
     * 缓存条目承载的 CopyFunction 是三参数形式（origin, target, registry），配对结果与 registry 无关：
     * registry 只在执行期参与逐属性查表，因此既不入键，也不影响计划内容。
     */
    private static final Cache<CopyKey, CopyFunction<?, ?>> BEAN_COPIER_CACHE =
            newPlanCache();

    /**
     * 创建入口计划缓存：在就地写 / 重建计划外再包一层目标实例工厂，按类型对索引。
     * <p>
     * 与 {@link #BEAN_COPIER_CACHE} 分开存放：{@code copyInto} 的合法目标可以没有无参构造器，
     * 工厂校验不能挂在共用计划上，否则就地写会被创建入口的前置条件误伤。
     * 缓存值忽略 {@code target} 参数（实例由计划内部创建），调用方传 {@code null} 占位。
     */
    private static final Cache<CopyKey, CopyFunction<?, ?>> BEAN_CREATOR_CACHE =
            newPlanCache();

    /**
     * 计划缓存共用配置：弱值 + 条数上限 + 访问过期。
     * <p>
     * 计划只是优化，淘汰后按需重建；上限防止动态代理等极端场景无界增长，
     * 访问过期让不活跃条目自行移除，连带释放强键持有的 Class 引用。
     */
    private static <K, V> Cache<K, V> newPlanCache() {
        return Caffeine.newBuilder()
                .weakValues()
                .maximumSize(2048)
                .expireAfterAccess(Duration.ofMinutes(10))
                .build();
    }

    private BeanCopier() {
        // 工具类不允许实例化。
    }

    /**
     * 清空计划缓存，供容器卸载或热部署时主动释放对来源/目标 Class 的强引用。
     * <p>
     * 两个缓存都以强键保存类型对、弱值保存计划；计划被回收后，死条目仍会由强键持有
     * Class 引用，直到下一次缓存维护。应用服务器共享 ClassLoader 场景下，容器卸载前调用
     * 本方法可避免旧应用的 DTO Class 被 ByteBean 缓存拖住。
     * <p>
     * 清理后下一次复制按需重建计划，复制结果不变。
     */
    public static void clearCaches() {
        BEAN_COPIER_CACHE.invalidateAll();
        BEAN_CREATOR_CACHE.invalidateAll();
        BEAN_COPIER_CACHE.cleanUp();
        BEAN_CREATOR_CACHE.cleanUp();
    }

    // ------------------------------------------------------------------------
    // 创建入口
    // ------------------------------------------------------------------------

    /**
     * Class 参数入口：自动创建目标实例 + 属性填充。
     * <p>
     * 目标 Bean：调用无参构造器创建（可见性不限），然后 setter 填充；
     * 目标 Record：调用规范构造器重建新实例（jls 8.10，按组件类型序列精确匹配）。
     * <p>
     * 每次调用按新建键查询弱引用缓存：同一键实例复用计划，否则重新解析，复制结果不变。
     *
     * @param origin      来源对象，非 null
     * @param targetClass 目标类型，非 null
     * @param <O>         来源类型
     * @param <T>         目标类型
     * @return 新建并填充好的目标实例（Bean 和 Record 均为新实例）
     * @throws NullPointerException     origin 或 targetClass 为 null
     * @throws IllegalArgumentException 目标不可创建：Bean 目标不可实例化（primitive / 数组 / interface / abstract / enum）
     *                                  或缺少 public 无参构造器；Record 目标缺少 public 规范构造器
     */
    public static <O, T> T copy(O origin, Class<T> targetClass) {
        Objects.requireNonNull(origin, "origin must not be null");
        Objects.requireNonNull(targetClass, "targetClass must not be null");

        // 目标实例由计划内部创建：Bean 走已固化的无参构造器工厂，Record 走规范构造器重建，
        // 每份对象都不再查询构造器索引。
        final CopyFunction<O, T> plan = resolveCreator(origin.getClass(), targetClass);
        return plan.copy(origin, null, ConverterLookup.NONE);
    }

    /**
     * 克隆：按来源对象的运行时类型创建新实例并复制属性。
     * <p>
     * 等价于 {@code copy(origin, (Class<T>) origin.getClass())}：Bean 走无参构造器，
     * Record 走规范构造器重建；复制深度与其它入口一致，只搬运引用，不做深拷贝。
     *
     * @param origin 来源对象，非 null
     * @param <T>    来源与目标类型
     * @return 克隆出的新实例
     * @throws NullPointerException     origin 为 null
     * @throws IllegalArgumentException 运行时类型不可创建（不可实例化或缺少 public 构造器）
     */
    @SuppressWarnings("unchecked")
    public static <T> T clone(T origin) {
        Objects.requireNonNull(origin, "origin must not be null");
        return copy(origin, (Class<T>) origin.getClass());
    }

    /**
     * 带 ConverterRegistry 的 Class 参数入口：自动创建目标实例 + 属性填充，支持类型转换。
     * <p>
     * 与 {@link #copy(Object, Class)} 的差异：执行期传入 registry，
     * lambda 内部动态查表救回类型 mismatch、覆盖严格匹配。配对计划与 registry 无关，
     * 因此与基础入口共用同一份弱引用计划缓存。
     * <p>
     * Registry 为 null 或 entries 为空时，内部转为 {@code null} 传 lambda，
     * 直接走严格匹配快路径，零额外开销。
     *
     * @param origin      来源对象，非 null
     * @param targetClass 目标类型，非 null
     * @param registry    类型转换器注册表；为 null 或 entries 为空时退化为严格匹配快路径
     * @param <O>         来源类型
     * @param <T>         目标类型
     * @return 新建并填充好的目标实例
     * @throws NullPointerException     origin 或 targetClass 为 null
     * @throws IllegalArgumentException 目标不可创建（同 {@link #copy(Object, Class)}）
     */
    public static <O, T> T copy(O origin, Class<T> targetClass, ConverterRegistry registry) {
        Objects.requireNonNull(origin, "origin must not be null");
        Objects.requireNonNull(targetClass, "targetClass must not be null");

        // 规范化：null 或空 → 空查找走快路径，避免空 registry 每次查表白费。
        final ConverterLookup effectiveLookup = lookupOf(registry);

        final CopyFunction<O, T> plan = resolveCreator(origin.getClass(), targetClass);
        return plan.copy(origin, null, effectiveLookup);
    }

    // ------------------------------------------------------------------------
    // 就地写入口
    // ------------------------------------------------------------------------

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
     * @throws NullPointerException     origin 或 target 为 null
     * @throws IllegalArgumentException target 是 Record 实例时抛出
     */
    public static <O, T> T copyInto(O origin, T target) {
        Objects.requireNonNull(origin, "origin must not be null");
        Objects.requireNonNull(target, "target must not be null");

        if (target.getClass().isRecord()) {
            throw new IllegalArgumentException(
                    "Cannot copy in-place to Record target " + target.getClass().getName()
                            + ". Record is immutable and has no setter. "
                            + "Use BeanCopier.copy(origin, " + target.getClass().getSimpleName() + ".class) to create a new instance.");
        }

        final CopyFunction<O, T> plan = resolveCopier(origin.getClass(), target.getClass());
        return plan.copy(origin, target, ConverterLookup.NONE);
    }

    /**
     * 带 ConverterRegistry 的就地写入口：写入已有 Bean 实例，支持类型转换。
     * <p>
     * 与 {@link #copyInto(Object, Object)} 的差异：执行期传入 registry 动态查表。
     * 配对计划与 registry 无关，与基础入口共用同一份弱引用计划缓存。
     * <p>
     * Record 目标仍然抛 {@link IllegalArgumentException}——converter 不能让 Record 变成可就地写的类型，
     * 物理不可能（Record 是 final + 组件字段 final + 无 setter）。
     * Registry 为 null 或 entries 为空时退化为严格匹配快路径（同 {@link #copyInto(Object, Object)} 语义）。
     *
     * @param origin   来源对象，非 null
     * @param target   目标 Bean 实例，非 null，且不得是 Record 实例
     * @param registry 类型转换器注册表；为 null 或 entries 为空时退化为严格匹配快路径
     * @param <O>      来源类型
     * @param <T>      目标类型
     * @return 返回原 target 实例（已就地写入）
     * @throws NullPointerException     origin 或 target 为 null
     * @throws IllegalArgumentException target 是 Record 实例时抛出
     */
    public static <O, T> T copyInto(O origin, T target, ConverterRegistry registry) {
        Objects.requireNonNull(origin, "origin must not be null");
        Objects.requireNonNull(target, "target must not be null");

        if (target.getClass().isRecord()) {
            throw new IllegalArgumentException(
                    "Cannot copy in-place to Record target " + target.getClass().getName()
                            + ". Record is immutable and has no setter. "
                            + "Use BeanCopier.copy(origin, " + target.getClass().getSimpleName() + ".class) to create a new instance.");
        }

        // 规范化：null 或空 → 空查找走快路径。
        final ConverterLookup effectiveLookup = lookupOf(registry);
        final CopyFunction<O, T> plan = resolveCopier(origin.getClass(), target.getClass());
        return plan.copy(origin, target, effectiveLookup);
    }

    // ------------------------------------------------------------------------
    // 计划解析辅助方法
    // ------------------------------------------------------------------------

    /**
     * 按类型对查询缓存的执行计划，未命中时由 {@link CopyResolver} 解析；两个就地写入口共用。
     *
     * @param originClass 来源类型
     * @param targetClass 目标类型
     * @param <O>         来源类型
     * @param <T>         目标类型
     * @return 复制函数
     */
    @SuppressWarnings("unchecked")
    private static <O, T> CopyFunction<O, T> resolveCopier(Class<?> originClass, Class<?> targetClass) {
        return (CopyFunction<O, T>) BEAN_COPIER_CACHE.get(new CopyKey(originClass, targetClass), CopyResolver::resolve);
    }

    /**
     * 按类型对查询缓存的创建入口计划，未命中时由 {@link #createPlan} 解析；两个创建入口共用。
     *
     * @param originClass 来源类型
     * @param targetClass 目标类型
     * @param <O>         来源类型
     * @param <T>         目标类型
     * @return 复制函数，{@code target} 参数被忽略
     */
    @SuppressWarnings("unchecked")
    private static <O, T> CopyFunction<O, T> resolveCreator(Class<?> originClass, Class<T> targetClass) {
        return (CopyFunction<O, T>) BEAN_CREATOR_CACHE.get(new CopyKey(originClass, targetClass), BeanCopier::createPlan);
    }

    /**
     * 注册表 → 查找函数：把本包内的 {@link ConverterRegistry#lookup} 转成计划可用的函数，
     * 使 {@code copier.internal} 无需接触注册表；null 或空表归一为 {@link ConverterLookup#NONE}。
     *
     * @param registry 调用方传入的注册表，可为 null
     * @return 查找函数，永不为 null
     */
    private static ConverterLookup lookupOf(ConverterRegistry registry) {
        return (registry == null || registry.isEmpty()) ? ConverterLookup.NONE : registry::lookup;
    }

    /**
     * 创建入口计划：目标可创建性校验 + 就地写 / 重建计划 + 目标实例工厂。
     * <p>
     * 校验只看目标类自身声明的 public 构造器（Bean 为 public 无参、Record 为 public 规范构造器），
     * 不读运行期模块开放度，因此同一段调用在 classpath 与模块路径下结论一致。
     * Record 目标的实例由重建计划自身创建，复制函数原样复用；Bean 目标在通过校验后解析一次
     * {@link ConstructorAccessors}，后续每份对象只调用零参入口创建。
     * 校验只属于创建入口：{@code copyInto} 的合法目标可以没有无参构造器，不走本方法。
     *
     * @param key 复制键
     * @param <O> 来源类型
     * @param <T> 目标类型
     * @return 复制函数，{@code target} 参数被忽略
     * @throws IllegalArgumentException 目标不可创建：Bean 目标不可实例化或缺少 public 无参构造器，
     *                                  Record 目标缺少 public 规范构造器
     */
    @SuppressWarnings("unchecked")
    private static <O, T> CopyFunction<O, T> createPlan(CopyKey key) {
        final Class<T> targetClass = (Class<T>) key.targetClass();
        // 先校验目标可创建，再解析配对计划：不满足前提的类型在解析配对前就失败，
        // 不触发对目标继承链的方法视图构建。
        requireCreatableTarget(targetClass);
        final CopyFunction<O, T> copier = (CopyFunction<O, T>) BEAN_COPIER_CACHE.get(key, CopyResolver::resolve);
        if (targetClass.isRecord()) {
            return copier;
        }
        final Supplier<T> targetFactory = targetFactory(targetClass);
        return (origin, ignored, lookup) -> copier.copy(origin, targetFactory.get(), lookup);
    }

    // 目标可创建性统一判据：只看目标类自身声明的 public 构造器，与运行期模块开放度无关。
    private static void requireCreatableTarget(Class<?> targetClass) {
        if (targetClass.isRecord()) {
            requirePublicCanonicalConstructor(targetClass);
            return;
        }
        final String kind = uninstantiableKind(targetClass);
        if (kind != null) {
            throw new IllegalArgumentException(
                    "Cannot create instance of " + targetClass.getName() + ": " + kind + " is not instantiable.");
        }
        final Constructor<?> noArgConstructor = ReflectUtil.getNoArgConstructor(targetClass);
        if (noArgConstructor == null || !Modifier.isPublic(noArgConstructor.getModifiers())) {
            throw new IllegalArgumentException(
                    "Cannot create instance of " + targetClass.getName()
                            + ": no public no-arg constructor. Bean target requires a public no-arg constructor for auto-creation.");
        }
    }

    // 按 Java 语言规则区分不可实例化的类型形态，顺序与语言定义一致：enum 可能同时带 abstract 修饰符。
    private static String uninstantiableKind(Class<?> targetClass) {
        if (targetClass.isPrimitive()) {
            return "primitive type";
        }
        if (targetClass.isArray()) {
            return "array type";
        }
        if (Enum.class.isAssignableFrom(targetClass)) {
            return "enum";
        }
        if (targetClass.isInterface()) {
            return "interface";
        }
        return Modifier.isAbstract(targetClass.getModifiers()) ? "abstract class" : null;
    }

    // 规范构造器按分量类型序列精确定位；JLS 保证 public record 必有 public 规范构造器。
    private static void requirePublicCanonicalConstructor(Class<?> recordClass) {
        final RecordComponent[] components = recordClass.getRecordComponents();
        final Class<?>[] componentTypes = new Class<?>[components.length];
        for (int i = 0; i < components.length; i++) {
            componentTypes[i] = components[i].getType();
        }
        final Constructor<?> canonicalConstructor;
        try {
            canonicalConstructor = recordClass.getDeclaredConstructor(componentTypes);
        } catch (NoSuchMethodException e) {
            throw new IllegalArgumentException(
                    "Cannot create instance of " + recordClass.getName() + ": no canonical constructor.", e);
        }
        if (!Modifier.isPublic(canonicalConstructor.getModifiers())) {
            throw new IllegalArgumentException(
                    "Cannot create instance of " + recordClass.getName()
                            + ": no public canonical constructor. Record target requires a public canonical constructor.");
        }
    }

    /**
     * 创建 Bean 目标实例的工厂：解析构造器访问器，每个类型对只执行一次。
     * <p>
     * 可创建性已由 {@link #requireCreatableTarget(Class)} 按 public 无参构造器判定，
     * 此处只负责取得执行入口；执行期仍取不到访问（运行期模块限制）时按环境兜底失败，
     * 消息不出现 core 概念。
     *
     * @param beanClass 目标 Bean 类，须为可变 Bean，不含 Record
     * @param <T>       Bean 类型
     * @return 目标实例工厂
     * @throws IllegalArgumentException 运行期取不到构造器访问时抛出
     */
    @SuppressWarnings("unchecked")
    private static <T> Supplier<T> targetFactory(Class<T> beanClass) {
        final ConstructorAccessors accessors = ConstructorAccessors.of(beanClass).orElseThrow(
                () -> new IllegalArgumentException("Cannot obtain constructor access for "
                        + beanClass.getName() + " in the current runtime."));
        return () -> (T) accessors.newInstance();
    }

}
