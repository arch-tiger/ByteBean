package io.github.archtiger.bytebean.core.fixtures.method;

import lombok.Getter;

/**
 * 返回类型约束查询夹具：提供 String 返回值的 getValue() 方法。
 */
@Getter
public class MethodReturnTypeEntity {

    private final String value = "return-type";
}
