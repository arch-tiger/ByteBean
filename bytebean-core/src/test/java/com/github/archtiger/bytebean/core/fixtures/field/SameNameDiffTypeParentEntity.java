package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 K 的父类：声明 public String 字段 {@code dup}（"parent-dup"）。
 * <p>
 * 子类 {@link SameNameDiffTypeChildEntity} 声明同名但类型为 int 的字段 {@code dup}，
 * 用于验证「同名异类型字段按字段名去重、保留子类声明」（EB-049）：
 * 索引空间中 {@code dup} 只出现 1 次，父类 String 版本不入索引。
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
