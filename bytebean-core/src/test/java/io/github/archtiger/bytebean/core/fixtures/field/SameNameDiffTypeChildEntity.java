package io.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 K：同名异类型子类实体，继承 {@link SameNameDiffTypeParentEntity}。
 * <p>
 * 父类声明 {@code public String dup}（"parent-dup"），本类声明 {@code public int dup}（7）。
 * 用例 EB-049 验证父子同名字段各占一项、子类在前：按名命中子类 int 字段读得 7，
 * 父类 String 字段对象可精确命中另一索引并读得 "parent-dup"。
 * 构造器声明为 public，供跨包测试类实例化。
 */
public class SameNameDiffTypeChildEntity extends SameNameDiffTypeParentEntity {

    /** 子类同名 int 字段，遮蔽父类 String 同名字段；索引空间保留本声明 */
    public int dup = 7;

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public SameNameDiffTypeChildEntity() {
    }
}
