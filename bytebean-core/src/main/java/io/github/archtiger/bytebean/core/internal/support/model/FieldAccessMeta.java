package io.github.archtiger.bytebean.core.internal.support.model;

import io.github.archtiger.bytebean.core.Internal;

import java.lang.reflect.Field;

/**
 * 字段访问元数据。权限规则在 resolver 中计算一次，所有下游统一消费。
 *
 * @param field    反射字段
 * @param writable 是否允许写入
 * @author archtiger
 */
@Internal
public record FieldAccessMeta(Field field, boolean writable) {
}
