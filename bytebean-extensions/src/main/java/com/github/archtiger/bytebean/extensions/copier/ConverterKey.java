package com.github.archtiger.bytebean.extensions.copier;

/**
 * Converter 匹配键：标识一对类型转换（fromType → toType），作为 {@link ConverterRegistry} 的 Map key。
 * <p>
 * 纯数据载体，equals/hashCode 由 record 天然保证，适合做 Map key。
 * 仅由 fromType + toType 两字段组成——类型转换器解决的是「这个类型的值怎么转成那个类型」，
 * 而不是「这个字段的值怎么转成那个类型」。多场景隔离通过不同的 Registry 实例实现，
 * 不在一个 Registry 里塞多个同 key converter 用 fieldName 分流。
 *
 * @author ZIJIDELU
 * @param fromType 来源类型（getter 返回类型）
 * @param toType   目标类型（setter 参数类型 / Record 组件类型）
 */
public record ConverterKey(Class<?> fromType, Class<?> toType) {
}
