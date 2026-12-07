package com.github.archtiger.bytebean.extensions.fixtures.entity;

public class HiddenFieldChildEntity extends HiddenFieldBaseEntity {

    private String data;

    @Override
    public String getData() {
        return data;
    }

    @Override
    public void setData(String data) {
        this.data = data;
    }
}
