package io.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 父类夹具：覆盖字段/方法/构造器的父类侧规则。
 */
public class ResolverParentEntity implements ResolverDefaultMethodHolderFixture {

    /** public 实例字段，应进入索引。 */
    public String publicField = "parent-public";

    /** protected 实例字段，应进入索引。 */
    protected int protectedField = 1;

    /** 包私有实例字段，应进入索引。 */
    String defaultField = "parent-default";

    /** private 实例字段，按 README 规则进入索引。 */
    private String privateField = "parent-private";

    /** final 字段可读不可写，writable 应为 false。 */
    public final int finalField = 42;

    /** static 字段不属于实例成员，不进入索引。 */
    public static int staticField = 7;

    /** transient 字段按普通实例字段处理，应进入索引。 */
    public transient int transientField = 8;

    /** 与子类同签名同返回类型，用于验证父子声明各保留一项、子类在前。 */
    public String getValue() {
        return "parent";
    }

    /** public 实例方法，应进入索引。 */
    public void parentPublic() {
    }

    /** public final 实例方法，应进入索引。 */
    public final void parentFinal() {
    }

    /** protected 实例方法，按 README 规则进入索引。 */
    protected void parentProtected() {
    }

    /** 包私有实例方法，按 README 规则进入索引。 */
    void parentDefault() {
    }

    /** private 实例方法，按 README 规则进入索引。 */
    private void parentPrivate() {
    }

    /** static 方法不属于实例方法，不进入索引。 */
    public static void parentStatic() {
    }
}
