package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 父类夹具 B：覆盖各权限实例方法、final / static 方法与同签名替换来源。
 */
public class MethodParentEntity {

    /** public 实例方法。 */
    public String parentPublic() {
        return "parent-public";
    }

    /** protected 实例方法。 */
    protected String parentProtected() {
        return "parent-protected";
    }

    /** 包私有实例方法。 */
    String parentDefault() {
        return "parent-default";
    }

    /** private 实例方法，按 README 规则仍可索引。 */
    private String parentPrivate() {
        return "parent-private";
    }

    /** final 实例方法，可索引可调用。 */
    public final String parentFinal() {
        return "parent-final";
    }

    /** static 方法，不参与实例索引。 */
    public static void parentStatic() {
    }

    /** 用于验证同签名替换的父类方法。 */
    public String parentToString() {
        return "parent-toString";
    }
}
