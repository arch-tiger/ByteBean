package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 子类夹具 C：覆盖当前类权限方法，并覆写父类 public 方法。
 */
public class MethodChildEntity extends MethodParentEntity {

    /** 当前类 public 方法。 */
    public String childPublic() {
        return "child-public";
    }

    /** 当前类 private 方法，按 README 规则仍可索引。 */
    private String childPrivate() {
        return "child-private";
    }

    /** 覆写父类同签名方法，全局索引只保留子类声明。 */
    @Override
    public String parentPublic() {
        return "child-override-parentPublic";
    }
}
