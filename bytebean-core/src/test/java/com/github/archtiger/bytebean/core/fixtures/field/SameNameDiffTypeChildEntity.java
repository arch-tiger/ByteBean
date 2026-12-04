package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 K：同名异类型子类实体，继承 {@link SameNameDiffTypeParentEntity}。
 * <p>
 * 父类声明 {@code public String dup}（"parent-dup"），本类声明 {@code public int dup}（7）。
 * 用例 EB-049 验证索引空间按字段名唯一映射、保留子类声明：
 * {@code dup} 只出现 1 次（子类 int 字段），读取得 7，父类 String 版本不入索引。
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
