package com.github.archtiger.bytebean.core.support.model;

import java.lang.reflect.Field;

/**
 * 字段访问元数据。
 * <p>
 * 字段进入列表即表示可读；{@link #writable()} 单独标记是否可写。
 * 权限规则只在 {@link com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver#resolveFields(Class)}
 * 中计算一次，所有 invoker 与字节码生成器统一消费本对象。
 *
 * @param field    反射字段
 * @param writable 是否允许写入
 * @author archtiger
 */
public record FieldAccessMeta(Field field, boolean writable) {
}
