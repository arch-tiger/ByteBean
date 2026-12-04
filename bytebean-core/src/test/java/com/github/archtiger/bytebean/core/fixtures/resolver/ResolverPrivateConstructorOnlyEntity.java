package com.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 仅声明 private 无参构造器的夹具，用于验证构造器解析不按权限过滤。
 */
public class ResolverPrivateConstructorOnlyEntity {

    /**
     * private 构造器仍应进入构造器索引，且元数据标记为可调用。
     */
    private ResolverPrivateConstructorOnlyEntity() {
    }
}
