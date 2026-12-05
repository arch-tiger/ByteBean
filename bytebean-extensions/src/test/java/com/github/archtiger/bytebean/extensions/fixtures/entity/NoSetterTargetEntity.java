package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 无 setter 目标夹具：仅有 getter，属性恒为构造时的 keep 值。
 */
public class NoSetterTargetEntity {

    private String title = "keep";

    public String getTitle() {
        return title;
    }
}
