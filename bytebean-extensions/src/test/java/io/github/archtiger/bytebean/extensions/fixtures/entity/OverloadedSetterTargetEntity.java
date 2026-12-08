package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;

/**
 * 同名 setName 重载夹具，验证单参 setter 正常配对。
 */
@Getter
public class OverloadedSetterTargetEntity {

    private String name;

    public void setName(String name) {
        this.name = name;
    }

    public void setName(String name, String fallback) {
        this.name = name == null ? fallback : name;
    }
}
