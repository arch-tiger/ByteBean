package io.github.archtiger.bytebean.copier;

import java.util.Objects;
import java.util.function.Function;

/**
 * 类型转换器：负责一对类型间的值转换。
 * <p>
 * 核心职责：
 * <ul>
 *   <li>自声明匹配键（{@link ConverterKey} = fromType + toType），{@link ConverterRegistry} 以此作为 Map key 做 O(1) 查表。</li>
 *   <li>执行类型转换：{@link #convert(Object)} 只关心值本身，不感知字段名。</li>
 * </ul>
 * <p>
 * 设计决策：Converter 不携带 fieldName 维度——类型转换器解决的是「这个类型的值怎么转成那个类型」，
 * 多场景（翻译解密、Excel 数值截断、常规类型转换）各自维护独立的 Registry 实例，
 * 不在一个 Registry 里塞多个同 key converter 用 fieldName 分流。
 * <p>
 * 关于 null 语义：就地写路径 getter 返回 null 时直接跳过 converter；
 * Record 重建路径 getter 返回 null 时 converter 仍会被调用（支持 null → 默认值填充）。
 * <p>
 * 最简用法：{@code Converter.of(String.class, Integer.class, Integer::parseInt)}
 *
 * @param <F> 来源类型（getter 返回类型）
 * @param <T> 目标类型（setter 参数类型 / Record 组件类型）
 * @author ZIJIDELU
 */
public interface Converter<F, T> {

    /**
     * 匹配键：fromType + toType 类型对。Registry 以此作为 Map key，查找时直接 get，O(1)。
     *
     * @return 转换类型对匹配键
     */
    ConverterKey getKey();

    /**
     * 执行类型转换：仅关心值本身，不感知字段名。
     *
     * @param from 来源值；就地写路径保证非 null，重建路径可能为 null（支持 null → 默认值填充）
     * @return 转换后的目标值；返回 null 时就地写路径跳过 setter（与"null 不覆盖"语义一致）
     */
    T convert(F from);

    /**
     * 工厂方法：创建一个 Converter。
     * <p>
     * 最简用法：{@code Converter.of(String.class, Integer.class, Integer::parseInt)}
     *
     * @param fromType 来源类型，非 null
     * @param toType   目标类型，非 null
     * @param fn       转换函数，非 null
     * @param <F>      来源类型
     * @param <T>      目标类型
     * @return Converter 实例，getKey() 返回 ConverterKey(fromType, toType)
     */
    static <F, T> Converter<F, T> of(Class<F> fromType, Class<T> toType, Function<F, T> fn) {
        Objects.requireNonNull(fromType, "fromType must not be null");
        Objects.requireNonNull(toType, "toType must not be null");
        Objects.requireNonNull(fn, "fn must not be null");
        final ConverterKey key = new ConverterKey(fromType, toType);
        return new Converter<>() {
            @Override
            public ConverterKey getKey() {
                return key;
            }

            @Override
            public T convert(F from) {
                return fn.apply(from);
            }
        };
    }
}
