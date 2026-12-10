package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;

/**
 * 仅 name 具备 public setter，其余写入入口分别为 protected / 包私有 / private。
 */
@Getter
public class NonPublicSetterTargetEntity {

    private String name;
    private Integer age;
    private Boolean enabled;
    private String note;

    public void setName(String name) {
        this.name = name;
    }

    /**
     * 准备非公开属性的旧值，方法名不以 set 开头，不进入 setter 视图。
     *
     * @param name    名称
     * @param age     年龄
     * @param enabled 启用标记
     * @param note    备注
     */
    public void initValues(String name, Integer age, Boolean enabled, String note) {
        this.name = name;
        this.age = age;
        this.enabled = enabled;
        this.note = note;
    }

    protected void setAge(Integer age) {
        this.age = age;
    }

    void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    private void setNote(String note) {
        this.note = note;
    }
}
