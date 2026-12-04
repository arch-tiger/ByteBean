package com.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 接口目标类型夹具：同时声明抽象方法和默认方法。
 */
public interface ResolverTargetInterfaceFixture {

    /**
     * 抽象方法，应进入方法索引并标记为可调用。
     */
    void abstractMethod();

    /**
     * 默认方法，应进入方法索引并标记为可调用。
     */
    default void defaultMethod() {
    }
}
