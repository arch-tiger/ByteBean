package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 与常见目标属性完全无交集的来源夹具（只有 label）。
 */
public class UnmatchedSourceEntity {

    private String label;

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }
}
