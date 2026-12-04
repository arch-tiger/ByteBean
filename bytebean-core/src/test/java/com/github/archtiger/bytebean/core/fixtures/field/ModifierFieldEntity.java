package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 F：修饰符字段实体，含 static / transient / 普通三个 int 字段。
 * <p>
 * 用例 FT-020 / FT-021 以 {@code staticField} / {@code transientField} 验证
 * 「static / transient 不参与」：两个字段的 getter / setter 索引均为 -1；
 * {@code normalField} 为唯一进入索引空间的字段，保证工厂可创建访问器。
 * 构造器声明为 public，供跨包测试类实例化。
 */
public class ModifierFieldEntity {

    /** static 字段，属于类而非实例，不进入索引空间 */
    static int staticField;

    /** transient 字段，不参与复制，不进入索引空间 */
    transient int transientField;

    /** 普通字段，唯一进入索引空间的字段 */
    int normalField;

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public ModifierFieldEntity() {
    }
}
