package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 L（子类）：声明 public int dupPrivate，遮蔽父类 {@link ShadowPrivateParentEntity#dupPrivate}（private String）。
 * <p>
 * 关键验证点：以本类为目标类时，索引空间中 dupPrivate 应只出现 1 次——保留子类 public int 声明，
 * 丢弃父类 private String 声明。同名字段当前类优先、替换父类定义，与方法规则「同签名方法子类优先替换」对称。
 * 用例 FT-048 验证：
 * <ul>
 *   <li>dupPrivate getter 索引 ≥ 0 且为 int 类型（值 7），不是 String；</li>
 *   <li>dupPrivate setter 索引 ≥ 0，写入后子类值变化；</li>
 *   <li>父类 private String dupPrivate 不进入索引空间（被同名替换丢弃）。</li>
 * </ul>
 */
public class ShadowPrivateChildEntity extends ShadowPrivateParentEntity {

    /**
     * 子类 public int dupPrivate，遮蔽父类 private String dupPrivate。
     * 不同类型（int vs String）+ 不同权限（public vs private），保证同名字段替换规则清晰可验证。
     * 初值 7 是用例断言的基准值。
     */
    public int dupPrivate = 7;

    /** 子类额外的 public 字段，保证索引空间不止 dupPrivate 一个条目 */
    public String childLabel = "child-label";

    /**
     * 构造器：需为 public 供跨包测试实例化。
     */
    public ShadowPrivateChildEntity() {
    }
}
