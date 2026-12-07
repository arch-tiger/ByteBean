package com.github.archtiger.bytebean.extensions.fixtures.entity;

public class PrivateNoArgCtorBeanEntity {

    private String name;

    private PrivateNoArgCtorBeanEntity() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
