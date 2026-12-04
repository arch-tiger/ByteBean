package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 D：私有字段实体，含一个 private 引用字段与一个 private 基本类型字段。
 * <p>
 * 用例 FT-001 以 {@code age} 验证可写字段 getter / setter 索引一致；
 * 用例 FT-011 以 {@code name} / {@code age} 验证「当前类 private 可读可写」。
 * 构造器声明为 public，供跨包测试类实例化。
 */
public class PrivateFieldEntity {

    /** 当前类 private 引用字段 */
    private String name;

    /** 当前类 private 基本类型字段 */
    private int age;

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public PrivateFieldEntity() {
    }
}
