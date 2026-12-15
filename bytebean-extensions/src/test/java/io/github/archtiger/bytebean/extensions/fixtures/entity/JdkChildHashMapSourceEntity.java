package io.github.archtiger.bytebean.extensions.fixtures.entity;

import java.util.HashMap;

/**
 * 继承 JDK 未开放模块公开类的复制源夹具：自有属性按 JavaBean 约定暴露，继承成员不参与配对。
 */
public class JdkChildHashMapSourceEntity extends HashMap<String, String> {

    /** 自有属性，可复制。 */
    private String name;

    /** 自有属性，可复制。 */
    private int age;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getAge() {
        return age;
    }

    public void setAge(int age) {
        this.age = age;
    }
}
