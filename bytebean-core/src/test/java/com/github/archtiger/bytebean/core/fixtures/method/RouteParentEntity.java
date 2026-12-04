package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 父类夹具：提供 private / protected 实例方法，用于验证按声明类路由调用。
 */
public class RouteParentEntity {

    /** private 方法仅由父类声明，调用时应路由到父类基础 invoker。 */
    private String parentPrivate() {
        return "parent-private";
    }

    /** protected 方法仅由父类声明，调用时应路由到父类基础 invoker。 */
    protected String parentProtected() {
        return "parent-protected";
    }
}
