package com.github.archtiger.bytebean.extensions.copier;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Converter 不可变容器：按类型对注册 converter，内部就是一张 Map。
 * <p>
 * 核心设计决策：
 * <ul>
 *   <li><b>单 Map 极简存储</b>：key = {@link ConverterKey}(fromType, toType)，
 *       value = Converter。同 key 注册多次，后者覆盖前者（Map 的天然语义，幂等）。</li>
 *   <li><b>Converter 自声明 key</b>：Registry 不做任何类型匹配逻辑——Converter 通过 {@link Converter#getKey()} 自报身份，
 *       Registry 只负责 put/get。</li>
 *   <li><b>不可变语义</b>：{@link #register} 返回新实例（构建新 Map → new ConverterRegistry），
 *       不修改原实例。调用方可安全地持有一个 Registry 多次使用。</li>
 *   <li><b>与缓存隔离</b>：Registry 不入缓存键——同一类型对在不同业务场景（翻译、Excel 导入、数值截断）
 *       需要不同 converter 配置，缓存后会串场。带 Registry 的调用每次现解析配对计划。</li>
 *   <li><b>多场景隔离靠实例</b>：不同场景维护不同的 Registry 实例，
 *       不在一个 Registry 里塞多个同 key converter 用 fieldName 分流。</li>
 * </ul>
 * <p>
 * 详细设计见 {@code docs/extensions/规范/Converter设计规范.md}。
 *
 * @author ZIJIDELU
 */
public final class ConverterRegistry {

    /** 单 Map：key = fromType + toType 类型对，value = Converter。同 key 后者覆盖前者。 */
    private final Map<ConverterKey, Converter<?, ?>> registry;

    /** 单例空 Registry：Map 为空，BeanCopier 入口层用此判断是否转发到缓存路径。 */
    private static final ConverterRegistry EMPTY = new ConverterRegistry(Collections.emptyMap());

    /**
     * 私有构造器：强制通过 {@link #empty()} 或 {@link #register(Converter)} 创建实例。
     *
     * @param registry Map 存储（不可变）
     */
    private ConverterRegistry(Map<ConverterKey, Converter<?, ?>> registry) {
        this.registry = registry;
    }

    /**
     * 获取空 Registry 单例。
     *
     * @return 空 Registry（Map 为空）
     */
    public static ConverterRegistry empty() {
        return EMPTY;
    }

    /**
     * 注册一个 converter。
     * <p>
     * 从 converter 自声明的 {@link Converter#getKey()} 取 key，put 进 Map。
     * 同 key 已有 converter 会被覆盖（后者覆盖前者，保持幂等）。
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

        // 构建新 Map 副本（不可变语义）。
        final Map<ConverterKey, Converter<?, ?>> newRegistry = new HashMap<>(this.registry);
        newRegistry.put(key, converter);
        return new ConverterRegistry(Collections.unmodifiableMap(newRegistry));
    }

    // ------------------------------------------------------------------------
    // 暴露给 CopyPlanBuilder 的内部 API
    // ------------------------------------------------------------------------

    /**
     * 查表：按 fromType + toType 返回匹配的 converter，O(1)。找不到返回 null。
     * <p>
     * 由 {@code CopyPlanBuilder} 在配对阶段调用。Converter 只按类型对匹配，不感知字段名。
     *
     * @param fromType getter 返回类型
     * @param toType   setter 参数类型 / Record 组件类型
     * @return 匹配的 converter，找不到返回 null
     */
    public Converter<?, ?> lookup(Class<?> fromType, Class<?> toType) {
        return registry.get(new ConverterKey(fromType, toType));
    }

    /**
     * Registry 是否为空（Map 无任何 converter）。
     * BeanCopier 入口层用 {@code registry == null || registry.isEmpty()} 判断是否转发到缓存路径。
     *
     * @return true 表示无任何 converter
     */
    public boolean isEmpty() {
        return registry.isEmpty();
    }
}
