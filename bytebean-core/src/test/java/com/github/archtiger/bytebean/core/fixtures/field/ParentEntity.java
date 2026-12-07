package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 B：父类实体，覆盖父类各修饰符字段。
 * <p>
 * 用例文档 {@code docs/core/测试用例/FieldInvoker测试用例.md} 规定的字段清单：
 * publicField（"parent-public"）、publicOnly（"parent-public-only"）、protectedField（10）、
 * 包私有 defaultField（"parent-default"）、private privateField、public final finalField（42）、
 * static parentStaticField、transient parentTransientField。
 * privateField 初值为 "parent-private"，随继承进入统一索引且可读可写（FT-045 ~ FT-047）；
 * 仅当子类声明同名字段时，本类 private 定义被替换、不入索引（FT-048）。
 * 本类同时作为 FT-009「当前类 protected 可读可写」的目标类。
 * 构造器声明为 public，供跨包测试类实例化。
 */
public class ParentEntity {

    /** 父类 public 字段，与子类 ChildEntity 同名，用于验证遮蔽规则（FT-018 / FT-019） */
    public String publicField = "parent-public";

    /** 父类 public 字段（子类不遮蔽），用于验证父类 public 可读可写（FT-012） */
    public String publicOnly = "parent-public-only";

    /** 父类 protected 字段，初值 10（FT-009 / FT-013） */
    protected int protectedField = 10;

    /** 父类包私有字段（FT-014：父类包私有可读可写；测试类跨包，只能经 invoker 访问） */
    String defaultField = "parent-default";

    /** 父类 private 字段，随继承进入统一索引且可读可写（FT-045 ~ FT-047）；子类有同名字段时被替换（FT-048） */
    private String privateField = "parent-private";

    /** 父类 public final 字段，只读不可写，初值 42（FT-028） */
    public final int finalField = 42;

    /** 父类 static 字段，不进入索引空间（FT-044） */
    static String parentStaticField;

    /** 父类 transient 字段，按普通实例字段处理，进入索引且可读可写（FT-044） */
    transient String parentTransientField;

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public ParentEntity() {
    }
}
