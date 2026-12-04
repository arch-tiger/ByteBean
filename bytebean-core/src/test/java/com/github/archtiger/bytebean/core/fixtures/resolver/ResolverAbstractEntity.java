package com.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * abstract 类夹具，用于验证构造器解析对 abstract 类的硬约束拦截。
 */
public abstract class ResolverAbstractEntity {

    /**
     * 受保护构造器：即使存在构造器，abstract 类型仍应在解析阶段被拒绝。
     */
    protected ResolverAbstractEntity() {
    }
}
