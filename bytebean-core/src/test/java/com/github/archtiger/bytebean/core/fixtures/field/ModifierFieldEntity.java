package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 F：修饰符字段实体，含 static / transient / 普通三个 int 字段。
 * <p>
 * 用例 FT-020 / FT-021 以 {@code staticField} / {@code transientField} 验证
 * 「static 不参与、transient 按普通字段处理」：staticField 的 getter / setter 索引均为 -1；
 * transientField 与 normalField 均进入索引空间且可读可写，保证工厂可创建访问器。
 * 构造器声明为 public，供跨包测试类实例化。
 */
public class ModifierFieldEntity {

    /** static 字段，属于类而非实例，不进入索引空间 */
    static int staticField;

    /** transient 字段，按普通实例字段处理，进入索引空间且可读可写（FT-021） */
    transient int transientField;

    /** 普通实例字段，进入索引空间且可读可写 */
    int normalField;

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public ModifierFieldEntity() {
    }
}
