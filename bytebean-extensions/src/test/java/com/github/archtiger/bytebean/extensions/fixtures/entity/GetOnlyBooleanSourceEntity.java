package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 仅以 getXxx 前缀暴露 boolean 属性的来源夹具，验证 get 前缀兜底配对。
 */
public class GetOnlyBooleanSourceEntity {

    private boolean active;

    public boolean getActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
