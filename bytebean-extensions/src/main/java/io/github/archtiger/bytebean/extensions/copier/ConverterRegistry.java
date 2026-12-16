package io.github.archtiger.bytebean.extensions.copier;

import io.github.archtiger.bytebean.core.support.Internal;

import java.util.*;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Converter 管理容器：按类型对累积注册 converter，内部就是一张 Map。
 * <p>
 * 核心设计决策：
 * <ul>
 *   <li><b>单 Map 极简存储</b>：key = {@link ConverterKey}(fromType, toType)，
 *       value = Converter。同 key 注册多次，后者覆盖前者（Map 的天然语义，幂等）。</li>
 *   <li><b>Converter 自声明 key</b>：Registry 不做任何类型匹配逻辑——Converter 通过 {@link Converter#getKey()} 自报身份，
 *       Registry 只负责 put/get。</li>
 *   <li><b>Builder 模式累积</b>：{@link #register} 原地 put 返回 {@code this} 支持链式调用，
 *       同一个 Registry 实例可累积多个 converter：{@code registry.register(c1).register(c2)}。</li>
 *   <li><b>与缓存隔离</b>：Registry 不入缓存键——同一类型对在不同业务场景（翻译、Excel 导入、数值截断）
 *       需要不同 converter 配置，缓存后会串场。带 Registry 的调用与无 Registry 共用同一份计划，
 *       转换在执行期按当次配置逐属性查表。</li>
 *   <li><b>多场景隔离靠实例</b>：不同场景维护不同的 Registry 实例，
 *       不在一个 Registry 里塞多个同 key converter 用 fieldName 分流。</li>
 * </ul>
 * <p>
 * 详细设计见 {@code docs/extensions/规范/ai-Converter设计规范.md}。
 *
 * @author ZIJIDELU
 */
public final class ConverterRegistry {

    private static final ConverterRegistry EMPTY = new ConverterRegistry(Collections.emptyMap());

    /**
     * 单 Map：key = fromType + toType 类型对，value = Converter。同 key 后者覆盖前者；支持并发注册与查找。
     */
    private final Map<ConverterKey, Converter<?, ?>> registry;

    /**
     * 创建空 Registry。
     */
    public ConverterRegistry() {
        this.registry = new ConcurrentHashMap<>();
    }

    /**
     * 私有构造器：用于 {@link #empty()} 单例。
     *
     * @param registry Map 存储（不可变）
     */
    private ConverterRegistry(Map<ConverterKey, Converter<?, ?>> registry) {
        this.registry = registry;
    }

    /**
     * 获取不可变空 Registry 单例；在其上调用 {@link #register} 抛 {@link UnsupportedOperationException}。
     *
     * @return 空 Registry 单例
     */
    public static ConverterRegistry empty() {
        return EMPTY;
    }

    /**
     * 注册一个 converter，原地 put 返回 this 支持链式调用。
     * <p>
     * 从 converter 自声明的 {@link Converter#getKey()} 取 key，put 进 Map。
     * 同 key 已有 converter 会被覆盖（后者覆盖前者，保持幂等）。
     *
     * @param converter 要注册的 converter，非 null
     * @return this，支持链式调用
     * @throws UnsupportedOperationException 在 {@link #empty()} 返回的不可变单例上注册时抛出
     */
    public ConverterRegistry register(Converter<?, ?> converter) {
        Objects.requireNonNull(converter, "converter must not be null");
        final ConverterKey key = converter.getKey();
        if (key == null || key.fromType() == null || key.toType() == null) {
            throw new IllegalArgumentException("converter.getKey() must return a non-null ConverterKey with non-null fromType/toType");
        }
        registry.put(key, converter);
        return this;
    }

    /**
     * 批量注册 converter，原地 put 返回 this 支持链式调用。
     *
     * @param converters 要注册的 converter 列表，非 null；元素非 null
     * @return this，支持链式调用
     */
    public ConverterRegistry registerAll(List<Converter<?, ?>> converters) {
        Objects.requireNonNull(converters, "converters must not be null");
        for (Converter<?, ?> converter : converters) {
            register(converter);
        }
        return this;
    }

    // ------------------------------------------------------------------------
    // 暴露给 CopyPlanBuilder 的内部 API
    // ------------------------------------------------------------------------

    /**
     * 查表：按 ConverterKey 返回匹配的 converter，O(1)。找不到返回 null。
     * <p>
     * ConverterKey 由调用方构造（一般是 new ConverterKey(getterReturnType, setterParamType)），
     * Registry 只负责从内部 Map 取值，不做额外包装。
     * <p>
     * 仅供复制计划构建期使用，属于内部 API：签名与行为可随版本演进，不承诺外部兼容。
     *
     * @param key 转换键，非 null
     * @return 匹配的 converter，找不到返回 null
     */
    @Internal
    public Converter<?, ?> lookup(ConverterKey key) {
        return registry.get(key);
    }

    /**
     * Registry 是否为空（Map 无任何 converter）。
     * BeanCopier 入口层用 {@code registry == null || registry.isEmpty()} 判断是否退化为无 Registry 的缓存快路径。
     *
     * @return true 表示无任何 converter
     */
    public boolean isEmpty() {
        return registry.isEmpty();
    }
}
