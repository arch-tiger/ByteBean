package io.github.archtiger.bytebean.core.internal.support.resolver;

import io.github.archtiger.bytebean.core.ReflectUtil;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Comparator;
import java.util.List;

/**
 * 字段域解析器：把 {@link ReflectUtil#getFields(Class)} 的原始字段视图解析为带索引的字段访问元数据列表。
 * <p>
 * 规则：
 * <ul>
 *   <li>校验：{@link ResolverValidation#validateCommon(Class)} 拦截 primitive/void/数组；</li>
 *   <li>过滤：{@link #shouldSkipField(Field)} 仅排除 static；</li>
 *   <li>属性：final 字段 {@link FieldAccessMeta#writable()} 为 false，其余均为 true；</li>
 *   <li>所有权限（含父类 private）、transient、synthetic 字段全部收录；父子同名字段全部保留。</li>
 * </ul>
 * 排序按类层级稳定排序（子类在前）；同一声明类内按「可写性 → 字段类型段位 → 视图顺序」排列，
 * 使 final 字段连续排在尾部、同类型字段各自连续，供字节码写入器按索引区间分派。
 *
 * @author ZIJIDELU
 */
final class FieldAccessMetaResolver {

    // 解析结果缓存（实现约定：解析一次、跨子类共享）：单层弱键弱值，无强引用时条目随 GC 回收，不阻止 Class 卸载；
    // 值内的 Field 反向引用目标 Class，但值本身只被弱引用
    private static final Cache<Class<?>, List<FieldAccessMeta>> RESOLVED_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private FieldAccessMetaResolver() {
    }

    /**
     * 解析字段访问元数据，按索引顺序排列。
     * <p>
     * 数据来源：{@link ReflectUtil#getFields(Class)} 的缓存结果（含目标类及全部父类的字段）。
     *
     * @param targetClass 目标类
     * @return 不可变字段访问元数据列表；无可用字段时返回空列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    static List<FieldAccessMeta> resolve(Class<?> targetClass) {
        ResolverValidation.validateCommon(targetClass);
        return RESOLVED_CACHE.get(targetClass, FieldAccessMetaResolver::doResolve);
    }

    private static List<FieldAccessMeta> doResolve(Class<?> targetClass) {
        final List<Field> rawFields = ReflectUtil.getFields(targetClass);
        ResolverValidation.checkMemberLimit(targetClass, rawFields.size());
        return rawFields.stream()
                .filter(field -> !shouldSkipField(field))
                .map(field -> new FieldAccessMeta(field, !Modifier.isFinal(field.getModifiers())))
                .sorted(indexOrder(targetClass))
                .toList();
    }

    // 排序键序即契约：字节码写入器依赖「final 连续在尾、同类型连续」的索引区间分派，调整任一键都会失效
    // 视图顺序兜底：List#sort 稳定排序，同声明类成员沿用原始反射视图相对顺序
    private static Comparator<FieldAccessMeta> indexOrder(Class<?> targetClass) {
        return Comparator
                .comparingInt((FieldAccessMeta access) ->
                        ClassHierarchy.declaringClassDepth(targetClass, access.field().getDeclaringClass()))
                .thenComparingInt(access -> access.writable() ? 0 : 1)
                .thenComparingInt(access -> typeRank(access.field().getType()));
    }

    // 字段类型段位：八种基本类型各占一段，引用类型归为一段；段位决定同类型字段在索引空间中连续
    private static int typeRank(Class<?> type) {
        if (type == byte.class) {
            return 0;
        } else if (type == short.class) {
            return 1;
        } else if (type == int.class) {
            return 2;
        } else if (type == long.class) {
            return 3;
        } else if (type == float.class) {
            return 4;
        } else if (type == double.class) {
            return 5;
        } else if (type == boolean.class) {
            return 6;
        } else if (type == char.class) {
            return 7;
        }
        return 8;
    }

    /**
     * 字段成员过滤：static 字段不属于实例成员，直接跳过。
     * synthetic 字段按普通实例字段收录，父子同名字段不做按名去重。
     *
     * @param field 当前遍历到的字段
     * @return {@code true} 表示跳过当前字段，{@code false} 表示应收录
     */
    private static boolean shouldSkipField(Field field) {
        return Modifier.isStatic(field.getModifiers());
    }
}
