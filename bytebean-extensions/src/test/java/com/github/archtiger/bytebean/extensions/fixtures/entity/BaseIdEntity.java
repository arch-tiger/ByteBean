package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 继承链父类夹具：id 与 Object 形态的 data，供子类遮蔽/协变场景使用。
 */
public class BaseIdEntity {

    private Integer id;
    private Object data;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Object getData() {
        return data;
    }

    public void setData(Object data) {
        this.data = data;
    }
}
