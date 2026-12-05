package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 提供 primitive int getValue 的来源夹具，与 primitive 组件 Record 精确匹配。
 */
public class IntValueSourceEntity {

    private int value;

    public int getValue() {
        return value;
    }

    public void setValue(int value) {
        this.value = value;
    }
}
