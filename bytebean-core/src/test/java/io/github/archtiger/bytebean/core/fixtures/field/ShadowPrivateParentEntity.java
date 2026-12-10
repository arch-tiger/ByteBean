package io.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 L（父类）：声明 private 字段 dupPrivate，被子类 {@link ShadowPrivateChildEntity} 的 public int dupPrivate 遮蔽。
 * <p>
 * 父类 private 字段按 README 规则进入索引；子类声明同名字段时，两者各占一项、子类在前。
 * 用例 FT-048 以本类字段对象精确命中父类声明，验证与子类同名字段互不干扰。
 */
public class ShadowPrivateParentEntity {

    /**
     * 父类 private String 字段，初值为 {@code parent-private-dup}，被子类
     * {@link ShadowPrivateChildEntity#dupPrivate}（public int）遮蔽。
     * 规则变更前：父类 private 不进索引；
     * 规则变更后：父类 private 进索引，但同名字段由子类优先替换，本字段应被丢弃。
     */
    @SuppressWarnings("unused")
    private String dupPrivate = "parent-private-dup";

    /** 父类普通 public 字段，保证父类有其他字段可访问 */
    public String parentLabel = "parent-label";

    /**
     * 构造器：需为 public 供跨包测试实例化。
     */
    public ShadowPrivateParentEntity() {
    }
}
