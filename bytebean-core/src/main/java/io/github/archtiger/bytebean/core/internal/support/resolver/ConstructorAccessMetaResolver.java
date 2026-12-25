package io.github.archtiger.bytebean.core.internal.support.resolver;

import io.github.archtiger.bytebean.core.ReflectUtil;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.List;

/**
 * 构造器域解析器：把 {@link ReflectUtil#getConstructors(Class)} 收集的原始视图
 * （仅目标类自身声明的构造器；构造器不继承）解析为构造器访问元数据列表。
 * <p>
 * 规则：
 * <ul>
 *   <li>校验 1：{@link ResolverValidation#validateCommon(Class)} 拦截 primitive/void/数组；</li>
 *   <li>校验 2：{@link #validateConstructable(Class)} 拦截接口、abstract 类与 enum 类；</li>
 *   <li>过滤层：无，不排除任何构造器；</li>
 *   <li>所有权限（public/protected/包私有/private）、synthetic、非静态成员内部类与外部实例首参构造器、varargs 构造器全部收录；</li>
 *   <li>private/protected 构造器能否成功创建取决于运行时模块开放与反射授权，失败由调用方处理。</li>
 * </ul>
 * 列表保留原始反射视图顺序（视图顺序）；无参入口按无参构造器本身定位，不依赖其索引为 0。
 *
 * @author ZIJIDELU
 */
final class ConstructorAccessMetaResolver {

    // 解析结果缓存（实现约定：解析一次）：单层弱键弱值，无强引用时条目随 GC 回收，不阻止 Class 卸载
    private static final Cache<Class<?>, List<ConstructorAccessMeta>> RESOLVED_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    // 不可构造的分类结果按 Class 弱键缓存：只缓存原因字符串，不缓存异常实例，
    // 因此重复调用不再重新分类；每次仍抛出新建的异常，类型、消息与抛出时机不变
    private static final Cache<Class<?>, String> UNCONSTRUCTABLE_REASONS =
            Caffeine.newBuilder()
                    .weakKeys()
                    .build();

    private ConstructorAccessMetaResolver() {
    }

    /**
     * 解析构造器访问元数据，按索引顺序排列。
     *
     * @param targetClass 目标类
     * @return 不可变构造器访问元数据列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void、数组、abstract 或 enum 类型时抛出
     */
    static List<ConstructorAccessMeta> resolve(Class<?> targetClass) {
        ResolverValidation.validateCommon(targetClass);
        return RESOLVED_CACHE.get(targetClass, ConstructorAccessMetaResolver::doResolve);
    }

    private static List<ConstructorAccessMeta> doResolve(Class<?> targetClass) {
        validateConstructable(targetClass);

        final List<Constructor<?>> rawConstructors = ReflectUtil.getConstructors(targetClass);
        ResolverValidation.checkMemberLimit(targetClass, rawConstructors.size());
        return rawConstructors.stream()
                .map(ctor -> new ConstructorAccessMeta(ctor, true))
                .toList();
    }

    /**
     * 构造器专属校验：接口、abstract 类与 enum 类不可实例化。
     * <p>
     * 接口没有可调用构造器，abstract 类构造器必然抛 {@link InstantiationException}，
     * enum 类构造器由 JVM 禁止通过反射或 MethodHandle 调用，因此直接抛异常；
     * 消息按目标类的实际形态给出准确类型说明。
     * 三个 resolver 独立入口，构造器 resolver 抛异常不影响字段/方法解析。
     *
     * @param targetClass 目标类（已通过 {@link ResolverValidation#validateCommon(Class)}）
     * @throws IllegalArgumentException targetClass 为接口、abstract 类或 enum 类时抛出
     */
    private static void validateConstructable(Class<?> targetClass) {
        final String cachedReason = UNCONSTRUCTABLE_REASONS.getIfPresent(targetClass);
        if (cachedReason != null) {
            throw unconstructable(targetClass, cachedReason);
        }
        final String reason = unconstructableReason(targetClass);
        if (reason != null) {
            UNCONSTRUCTABLE_REASONS.put(targetClass, reason);
            throw unconstructable(targetClass, reason);
        }
    }

    // 异常实例每次新建：复用旧实例会保留首次调用栈，调用方读到的栈与当次调用不符
    private static IllegalArgumentException unconstructable(Class<?> targetClass, String reason) {
        return new IllegalArgumentException(
                "ByteBean constructor resolver does not support target class: "
                        + targetClass.getName() + " (" + reason + ")");
    }

    // 按 enum → 接口 → abstract 类的顺序分类：枚举与接口都可能带 abstract 修饰符，不能据此判为抽象类
    private static String unconstructableReason(Class<?> targetClass) {
        if (Enum.class.isAssignableFrom(targetClass)) {
            return "enum instantiation is forbidden by JVM";
        }
        if (targetClass.isInterface()) {
            return "interface has no usable constructor";
        }
        if (Modifier.isAbstract(targetClass.getModifiers())) {
            return "abstract class has no usable constructor";
        }
        return null;
    }
}
