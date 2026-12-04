package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 C：子类实体，继承 {@link ParentEntity}。
 * <p>
 * 声明两个字段：当前类 private childField（"child"）与父类同名 public publicField
 * （"child-public"，遮蔽父类同名字段，父类定义被替换、不入索引）。
 * 索引空间按「声明类层级 → 类型描述符 → 字段名」分配，共 8 个字段：
 * 0 childField（子类 String）、1 publicField（子类 String）、
 * 2 finalField（父类 int，只读）、3 protectedField（父类 int）、
 * 4 defaultField（父类 String）、5 parentTransientField（父类 String）、
 * 6 privateField（父类 private String，可读可写）、7 publicOnly（父类 String）。
 * 父类 static 字段 parentStaticField 不进入索引空间。
 * 构造器声明为 public，供跨包测试类实例化。
 */
public class ChildEntity extends ParentEntity {

    /** 子类 private 字段，验证「当前类 private 可读可写」（FT-011 类场景，此处供 FT-023 查询） */
    private String childField = "child";

    /** 与父类同名的 public 字段，遮蔽父类声明；索引空间保留子类（FT-008 / FT-018 / FT-019） */
    public String publicField = "child-public";

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public ChildEntity() {
    }
}
