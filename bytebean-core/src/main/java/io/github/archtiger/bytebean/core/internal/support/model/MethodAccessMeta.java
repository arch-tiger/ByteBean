package io.github.archtiger.bytebean.core.internal.support.model;

import io.github.archtiger.bytebean.core.Internal;

import java.lang.reflect.Method;

/**
 * 方法访问元数据。权限规则在 resolver 中计算一次，所有下游统一消费。
 *
 * @param method    反射方法
 * @param invokable 是否允许调用
 * @author archtiger
 */
@Internal
public record MethodAccessMeta(Method method, boolean invokable) {
}
