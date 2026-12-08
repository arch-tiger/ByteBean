package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;

@Getter
public enum EnumBeanTargetEntity {

    INSTANCE;

    private String name;

    public void setName(String name) {
        this.name = name;
    }
}
