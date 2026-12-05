package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 同名 getAge 重载夹具，验证重载消歧不抛异常且无参版本参与配对。
 */
public class OverloadedGetterSourceEntity {

    private Integer age;

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }

    public Integer getAge(Integer defaultValue) {
        return age == null ? defaultValue : age;
    }
}
