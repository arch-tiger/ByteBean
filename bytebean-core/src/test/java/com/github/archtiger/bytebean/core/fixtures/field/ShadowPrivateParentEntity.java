package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 L（父类）：声明 private 字段 dupPrivate，被子类 {@link ShadowPrivateChildEntity} 的 public int dupPrivate 遮蔽。
 * <p>
 * 这个夹具专门用于验证 README 规则变更后「同名字段当前类优先、替换父类定义」的语义——
 * 父类 private 字段虽然进索引了（规则已放开父类 private），但同名时仍应保留子类声明、丢弃父类声明。
 * 用例 FT-048 以本类为目标类验证 dupPrivate 索引唯一性与子类声明优先。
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
