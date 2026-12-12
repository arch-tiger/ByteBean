package io.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 C：子类实体，继承 {@link ParentEntity}。
 * <p>
 * 声明两个字段：当前类 private childField（"child"）与父类同名 public publicField
 * （"child-public"），父子同名字段全部保留、子类在前。
 * 索引空间按「子类声明在前、父类声明在后、同类内可写性 → 字段类型 → 声明顺序」分配，共 9 个字段：
 * 0 childField（子类）、1 publicField（子类）、2 protectedField、3 publicField（父类）、
 * 4 publicOnly、5 defaultField、6 privateField、7 parentTransientField、8 finalField（只读）。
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
