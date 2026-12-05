package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 继承链子类夹具：自有 name，协变覆写 getData()/setData(String) 遮蔽父类 Object 版本。
 */
public class ExtendedNameEntity extends BaseIdEntity {

    private String name;
    private String data;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    @Override
    public String getData() {
        return data;
    }

    public void setData(String data) {
        this.data = data;
    }
}
