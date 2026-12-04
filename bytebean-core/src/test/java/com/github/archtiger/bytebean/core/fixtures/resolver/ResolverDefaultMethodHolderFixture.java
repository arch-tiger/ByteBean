package com.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 提供接口默认方法，用于验证 resolver 将接口默认方法按普通实例方法收录。
 */
public interface ResolverDefaultMethodHolderFixture {

    /**
     * 默认实例方法，应进入方法索引。
     */
    default void defaultMethod() {
    }
}
