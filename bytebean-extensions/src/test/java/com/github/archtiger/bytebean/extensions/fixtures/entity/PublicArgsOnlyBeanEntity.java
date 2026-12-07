package com.github.archtiger.bytebean.extensions.fixtures.entity;

public class PublicArgsOnlyBeanEntity {

    private String name;

    public PublicArgsOnlyBeanEntity(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
