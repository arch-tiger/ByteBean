package io.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 K 的父类：声明 public String 字段 {@code dup}（"parent-dup"）。
 * <p>
 * 子类 {@link SameNameDiffTypeChildEntity} 声明同名但类型为 int 的字段 {@code dup}，
 * 用于验证「父子同名字段全部保留、按名命中子类声明」（EB-049）：
 * 父类 String 声明仍占一个独立索引，按字段对象可精确读写。
 * 构造器声明为 public，供跨包测试类实例化。
 */
public class SameNameDiffTypeParentEntity {

    /** 父类 public String 字段，与子类同名字段类型不同 */
    public String dup = "parent-dup";

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public SameNameDiffTypeParentEntity() {
    }
}
