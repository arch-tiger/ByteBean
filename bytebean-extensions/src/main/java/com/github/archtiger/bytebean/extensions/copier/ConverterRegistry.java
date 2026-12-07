package com.github.archtiger.bytebean.extensions.copier;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Converter 不可变容器：按类型对注册 converter，内部用两张独立 Map 物理隔离通用与字段级。
 * <p>
 * 核心设计决策：
 * <ul>
 *   <li><b>Converter 自描述</b>：Registry 不做类型匹配逻辑——Converter 自己带 getType()（GENERIC/FIELD_SPECIFIC）
 *       和 getKey()（fromType + toType），Registry 只负责存储。</li>
 *   <li><b>双 Map 物理隔离</b>：通用 converter（GENERIC）存入 {@code generic} Map，
 *       字段级 converter（FIELD_SPECIFIC）存入 {@code field} Map。同 key 的两种 converter 天然不冲突，O(1) 查表。</li>
 *   <li><b>不可变语义</b>：{@link #register} 返回新实例（构建新 Map → new ConverterRegistry），
 *       不修改原实例。调用方可安全地持有一个 Registry 多次使用。</li>
 *   <li><b>与缓存隔离</b>：Registry 不入缓存键——同一类型对在不同业务场景（翻译、Excel 导入、数值截断）
 *       需要不同 converter 配置，缓存后会串场。带 Registry 的调用每次现解析配对计划。</li>
 * </ul>
 * <p>
 * 查表顺序（由 {@code CopyPlanBuilder} 负责执行，Registry 不暴露查表方法）：
 * <ol>
 *   <li>先查 {@code field} Map（字段级 converter），key = ConverterKey(fromType, toType)</li>
 *   <li>未命中 → 查 {@code generic} Map（通用 converter）</li>
 *   <li>都没有 → 该字段无 converter，跳过（就地写）或传 null（重建）</li>
 * </ol>
 * <p>
 * 详细设计见 {@code docs/extensions/规范/Converter设计规范.md}。
 *
 * @author ZIJIDELU
 */
public final class ConverterRegistry {

    /** 通用 converter（GENERIC）：key = fromType → toType 类型对，覆盖该类型对的所有字段。 */
    private final Map<ConverterKey, Converter<?, ?>> generic;

    /** 字段级 converter（FIELD_SPECIFIC）：key = fromType → toType 类型对，内部自行按 fieldName 分流。 */
    private final Map<ConverterKey, Converter<?, ?>> field;

    /** 单例空 Registry：两张 Map 均为空，BeanCopier 入口层用此判断是否转发到缓存路径。 */
    private static final ConverterRegistry EMPTY = new ConverterRegistry(Collections.emptyMap(), Collections.emptyMap());

    /**
     * 私有构造器：强制通过 {@link #empty()} 或 {@link #register(Converter)} 创建实例。
     *
     * @param generic 通用 converter Map
     * @param field   字段级 converter Map
     */
    private ConverterRegistry(Map<ConverterKey, Converter<?, ?>> generic, Map<ConverterKey, Converter<?, ?>> field) {
        this.generic = generic;
        this.field = field;
    }

    /**
     * 获取空 Registry 单例。
     *
     * @return 空 Registry（两张 Map 均为空）
     */
    public static ConverterRegistry empty() {
        return EMPTY;
    }

    /**
     * 注册一个 converter。
     * <p>
     * 根据 converter 自声明的 {@link Converter.Type} 自动分发到对应的 Map：
     * GENERIC → generic Map，FIELD_SPECIFIC → field Map。
     * 同 key 同类型的已有 converter 会被覆盖（后者覆盖前者，保持幂等）。
     *
     * @param converter 要注册的 converter，非 null
     * @return 新 Registry 实例（原实例不变）
     */
    public ConverterRegistry register(Converter<?, ?> converter) {
        if (converter == null) {
            throw new NullPointerException("converter must not be null");
        }
        final ConverterKey key = converter.getKey();
        if (key == null || key.fromType() == null || key.toType() == null) {
            throw new IllegalArgumentException("converter.getKey() must return a non-null ConverterKey with non-null fromType/toType");
        }

        // 构建新的 Map 副本（不可变语义）。
        final Map<ConverterKey, Converter<?, ?>> newGeneric = new HashMap<>(this.generic);
        final Map<ConverterKey, Converter<?, ?>> newField = new HashMap<>(this.field);

        switch (converter.getType()) {
            case GENERIC -> newGeneric.put(key, converter);
            case FIELD_SPECIFIC -> newField.put(key, converter);
            default -> throw new IllegalStateException("Unknown Converter.Type: " + converter.getType());
        }

        // 包装为不可变 Map（Collections.unmodifiableMap 比 ImmutableMap 轻量，且 EMPTY 本身就是不可变的）。
        return new ConverterRegistry(
                Collections.unmodifiableMap(newGeneric),
                Collections.unmodifiableMap(newField));
    }

    // ------------------------------------------------------------------------
    // 暴露给 CopyPlanBuilder 的内部 API
    // ------------------------------------------------------------------------

    /**
     * 查表：按优先级返回匹配的 converter（字段级 > 通用），找不到返回 null。
     * <p>
     * 由 {@code CopyPlanBuilder} 在配对阶段调用，O(1) 两次 Map.get。
     *
     * @param fromType getter 返回类型
     * @param toType   setter 参数类型 / Record 组件类型
     * @return 匹配的 converter，找不到返回 null
     */
    public Converter<?, ?> lookup(Class<?> fromType, Class<?> toType) {
        final ConverterKey key = new ConverterKey(fromType, toType);
        final Converter<?, ?> fieldHit = field.get(key);
        if (fieldHit != null) {
            return fieldHit;
        }
        return generic.get(key);
    }

    /**
     * Registry 是否为空（两张 Map 都空）。
     * BeanCopier 入口层用 {@code registry == null || registry.isEmpty()} 判断是否转发到缓存路径。
     *
     * @return true 表示无任何 converter
     */
    public boolean isEmpty() {
        return generic.isEmpty() && field.isEmpty();
    }
}
