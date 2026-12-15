package io.github.archtiger.bytebean.core.fixtures.field;

import java.util.ArrayList;

/**
 * 继承 JDK 未开放模块中公开类的字段夹具：只有子类自身声明的可访问字段进入索引。
 */
public class ArrayListChildFieldEntity extends ArrayList<String> {

    /** 当前类 public 字段，应进入统一索引。 */
    public int own;

    /** 当前类 private 字段，仍可按 README 规则索引。 */
    private String hidden = "hidden";

    /** 读取 private 字段，供测试确认其已进入索引。 */
    public String hidden() {
        return hidden;
    }
}
