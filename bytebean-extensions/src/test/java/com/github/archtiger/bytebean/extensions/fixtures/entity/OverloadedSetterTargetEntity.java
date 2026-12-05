package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 同名 setName 重载夹具，验证单参 setter 正常配对。
 */
public class OverloadedSetterTargetEntity {

    private String name;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setName(String name, String fallback) {
        this.name = name == null ? fallback : name;
    }
}
