package io.github.archtiger.bytebean.core.fixtures.entity;

import java.util.ArrayList;

/**
 * 继承 JDK 未开放模块公开类的 DTO 夹具：自有字段与 getter / setter 与继承成员并存。
 */
public class JdkChildArrayListDtoEntity extends ArrayList<String> {

    /** 自有字段，可读写。 */
    private String label;

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }
}
