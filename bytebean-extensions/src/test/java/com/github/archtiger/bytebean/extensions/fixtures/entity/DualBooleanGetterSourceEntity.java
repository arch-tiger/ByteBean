package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 同一属性同时声明 isActive 与 getActive 且返回值不同的来源夹具，验证 is 优先语义。
 */
public class DualBooleanGetterSourceEntity {

    public boolean isActive() {
        return true;
    }

    public boolean getActive() {
        return false;
    }
}
