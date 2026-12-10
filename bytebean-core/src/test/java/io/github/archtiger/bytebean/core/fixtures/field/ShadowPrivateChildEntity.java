package io.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 L（子类）：声明 public int dupPrivate，遮蔽父类 {@link ShadowPrivateParentEntity#dupPrivate}（private String）。
 * <p>
 * 关键验证点：以本类为目标类时，父子相同名称的 dupPrivate 各占一项，子类声明排在前面。
 * 用例 FT-048 验证：
 * <ul>
 *   <li>按名命中子类 public int 声明（值 7），写入只改子类字段；</li>
 *   <li>父类 private String 声明保留独立索引，按父类字段对象可精确读写。</li>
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
