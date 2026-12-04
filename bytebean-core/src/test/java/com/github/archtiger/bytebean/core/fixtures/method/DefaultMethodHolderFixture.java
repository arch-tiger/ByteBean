package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 接口夹具：提供默认方法，用于验证接口声明类路由与 INVOKEINTERFACE 调用。
 */
public interface DefaultMethodHolderFixture {

    /** 默认方法，应进入接口声明类的局部索引空间。 */
    default String defaultMethod() {
        return "default-method";
    }
}
