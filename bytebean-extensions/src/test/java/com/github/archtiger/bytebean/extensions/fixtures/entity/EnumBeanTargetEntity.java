package com.github.archtiger.bytebean.extensions.fixtures.entity;

public enum EnumBeanTargetEntity {

    INSTANCE;

    private String name;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
