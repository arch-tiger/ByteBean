package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 子类夹具：继承父类方法并提供当前类方法，用于验证统一索引下的跨类路由。
 */
public class RouteChildEntity extends RouteParentEntity {

    /** 当前类方法，声明类为子类。 */
    public String childPublic() {
        return "child-public";
    }
}
