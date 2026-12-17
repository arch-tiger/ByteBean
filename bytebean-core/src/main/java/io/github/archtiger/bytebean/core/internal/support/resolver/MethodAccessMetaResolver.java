package io.github.archtiger.bytebean.core.internal.support.resolver;

import io.github.archtiger.bytebean.core.ReflectUtil;
import io.github.archtiger.bytebean.core.internal.support.model.MethodAccessMeta;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * 方法域解析器：沿继承链收集方法原始视图并解析为带索引的方法访问元数据列表。
 * <p>
 * 数据来源：本类自行沿继承链收集的原始视图（当前类、父类链的全部实例方法与接口默认方法）。
 * {@link ReflectUtil#getMethods(Class)} 按 Hutool 口径做签名去重，被覆写的父类方法不在其视图中，
 * 而 ByteBean 索引空间要求父子同签名方法都保留，故方法域不复用该入口。
 * <p>
 * 规则：
 * <ul>
 *   <li>校验：{@link ResolverValidation#validateCommon(Class)} 拦截 primitive/void/数组；</li>
 *   <li>过滤：{@link #shouldSkipMethod(Method)} 仅排除 static 方法与 Object / Record 声明的方法；</li>
 *   <li>所有权限（含 private）、final、abstract、native、synthetic、桥接方法均收录，标记为可调用；</li>
 *   <li>父子同签名方法全部保留，不做按签名去重；同一反射对象等价重复只保留首次出现。</li>
 * </ul>
 * 排序按类层级稳定排序（子类在前），同一声明类内保留原始反射视图相对顺序（视图顺序）。
 * 返回列表顺序是下游 MethodGroup 分桶和索引分配的基础。
 *
 * @author ZIJIDELU
 */
final class MethodAccessMetaResolver {

    // 解析结果缓存（实现约定：解析一次、跨子类共享）：单层弱键弱值，无强引用时条目随 GC 回收，不阻止 Class 卸载；
    // 值内的 Method 反向引用目标 Class，但值本身只被弱引用
    private static final Cache<Class<?>, List<MethodAccessMeta>> RESOLVED_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private MethodAccessMetaResolver() {
    }

    /**
     * 解析方法访问元数据，按索引顺序排列。
     *
     * @param targetClass 目标类
     * @return 不可变方法访问元数据列表；无可用方法时返回空列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    static List<MethodAccessMeta> resolve(Class<?> targetClass) {
        ResolverValidation.validateCommon(targetClass);
        return RESOLVED_CACHE.get(targetClass, MethodAccessMetaResolver::doResolve);
    }

    private static List<MethodAccessMeta> doResolve(Class<?> targetClass) {
        final List<Method> rawMethods = collectRawMethods(targetClass);
        ResolverValidation.checkMemberLimit(targetClass, rawMethods.size());
        return rawMethods.stream()
                .filter(method -> !shouldSkipMethod(method))
                .map(method -> new MethodAccessMeta(method, true))
                .sorted(indexOrder(targetClass))
                .toList();
    }

    // 方法索引顺序：声明类层级（子类在前）；同类内由稳定排序沿用原始视图相对顺序
    private static Comparator<MethodAccessMeta> indexOrder(Class<?> targetClass) {
        return Comparator.comparingInt(access ->
                ClassHierarchy.declaringClassDepth(targetClass, access.method().getDeclaringClass()));
    }

    // 方法域原始视图：沿继承链展平「声明方法 + 接口默认方法」，distinct 按 Method#equals
    // （含声明类）只消同一方法的等价重复，父子同签名两份都保留，与 ReflectUtil 的 Hutool 键去重口径不同
    private static List<Method> collectRawMethods(Class<?> targetClass) {
        if (targetClass.isInterface()) {
            return Arrays.stream(targetClass.getMethods())
                    .peek(AccessibleObject::trySetAccessible)
                    .toList();
        }
        return Stream.<Class<?>>iterate(targetClass, Objects::nonNull, Class::getSuperclass)
                .flatMap(MethodAccessMetaResolver::declaredAndDefaultMethods)
                .distinct()
                .peek(AccessibleObject::trySetAccessible)
                .toList();
    }

    // 单个类型的候选方法：自身声明 + 直接实现接口的非抽象方法（default 方法）
    private static Stream<Method> declaredAndDefaultMethods(Class<?> type) {
        final Stream<Method> defaultMethods = Arrays.stream(type.getInterfaces())
                .flatMap(iface -> Arrays.stream(iface.getMethods()))
                .filter(method -> !Modifier.isAbstract(method.getModifiers()));
        return Stream.concat(Arrays.stream(type.getDeclaredMethods()), defaultMethods);
    }

    /**
     * 方法成员过滤：跳过 static 方法与 Object / Record 声明的方法。
     * synthetic 与桥接方法按普通实例方法收录；子类自行覆写的通用根类型方法 declaringClass 是子类，仍按普通方法收录。
     *
     * @param method 当前遍历到的方法
     * @return {@code true} 表示跳过当前方法，{@code false} 表示应收录
     */
    private static boolean shouldSkipMethod(Method method) {
        if (Modifier.isStatic(method.getModifiers())) {
            return true;
        }
        final Class<?> declaringClass = method.getDeclaringClass();
        return declaringClass == Object.class || declaringClass == Record.class;
    }
}
