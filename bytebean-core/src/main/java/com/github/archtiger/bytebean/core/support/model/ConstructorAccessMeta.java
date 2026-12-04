package com.github.archtiger.bytebean.core.support.model;

import java.lang.reflect.Constructor;

/**
 * 构造器访问元数据。
 * <p>
 * 构造器进入列表即表示可调用；{@link #invokable()} 单独标记是否允许调用。
 * 权限规则只在 {@link com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver#resolveConstructors(Class)}
 * 中计算一次，所有 invoker 与字节码生成器统一消费本对象。
 *
 * @param constructor 反射构造器
 * @param invokable   是否允许调用
 * @author archtiger
 */
public record ConstructorAccessMeta(Constructor<?> constructor, boolean invokable) {
}
