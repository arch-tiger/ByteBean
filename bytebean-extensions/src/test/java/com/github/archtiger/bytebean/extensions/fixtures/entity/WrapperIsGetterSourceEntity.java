package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 仅以 Boolean 包装类型 isXxx 暴露 enabled 的来源夹具，验证其被识别为 getter 并参与配对。
 */
public class WrapperIsGetterSourceEntity {

    private String name;
    private Boolean enabled;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }
}
