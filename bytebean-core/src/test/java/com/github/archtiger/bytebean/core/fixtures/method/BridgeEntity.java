package com.github.archtiger.bytebean.core.fixtures.method;

import java.util.function.Function;

/**
 * 夹具 K：实现泛型接口，编译器生成 apply(Object) 桥接方法。
 */
public class BridgeEntity implements Function<String, Integer> {

    @Override
    public Integer apply(String value) {
        return value.length();
    }
}
