package io.github.archtiger.bytebean.extensions.fixtures.entity;

import java.util.HashMap;

/**
 * 继承 JDK 未开放模块公开类的复制目标夹具：只接收自有属性，继承成员不被写入。
 */
public class JdkChildHashMapTargetEntity extends HashMap<String, String> {

    /** 自有属性，可被复制。 */
    private String name;

    /** 自有属性，可被复制。 */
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
