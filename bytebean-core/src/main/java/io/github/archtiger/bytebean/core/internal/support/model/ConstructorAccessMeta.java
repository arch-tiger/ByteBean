package io.github.archtiger.bytebean.core.internal.support.model;

import io.github.archtiger.bytebean.core.Internal;

import java.lang.reflect.Constructor;

/**
 * 构造器访问元数据。权限规则在 resolver 中计算一次，所有下游统一消费。
 *
 * @param constructor 反射构造器
 * @param invokable   是否允许调用
 * @author archtiger
 */
@Internal
public record ConstructorAccessMeta(Constructor<?> constructor, boolean invokable) {
}
