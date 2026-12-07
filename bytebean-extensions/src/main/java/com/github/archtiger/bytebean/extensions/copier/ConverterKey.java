package com.github.archtiger.bytebean.extensions.copier;

/**
 * Converter 匹配键：标识一对类型转换（fromType → toType），作为 {@link ConverterRegistry} 的 Map key。
 * <p>
 * 纯数据载体，equals/hashCode 由 record 天然保证，适合做 Map key。
 *
 * @author ZIJIDELU
 * @param fromType 来源类型（getter 返回类型）
 * @param toType   目标类型（setter 参数类型 / Record 组件类型）
 */
public record ConverterKey(Class<?> fromType, Class<?> toType) {
}
