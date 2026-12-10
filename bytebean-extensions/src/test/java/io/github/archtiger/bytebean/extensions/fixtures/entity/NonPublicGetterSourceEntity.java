package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Setter;

/**
 * 仅 name 具备 public getter，其余取值入口分别为 protected / 包私有 / private。
 */
@Setter
public class NonPublicGetterSourceEntity {

    private String name;
    private Integer age;
    private Boolean enabled;
    private String note;

    public String getName() {
        return name;
    }

    protected Integer getAge() {
        return age;
    }

    Boolean getEnabled() {
        return enabled;
    }

    private String getNote() {
        return note;
    }
}
