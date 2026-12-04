package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 子类夹具 D：对父类所有可替换实例方法声明同签名方法，用于验证当前类优先。
 */
public class SameSignatureChildEntity extends MethodParentEntity {

    @Override
    public String parentPublic() {
        return "child-parentPublic";
    }

    @Override
    protected String parentProtected() {
        return "child-parentProtected";
    }

    @Override
    String parentDefault() {
        return "child-parentDefault";
    }

    /** private 方法不可被覆写，但同签名声明会在索引去重时替换父类条目。 */
    private String parentPrivate() {
        return "child-parentPrivate";
    }

    @Override
    public String parentToString() {
        return "child-parentToString";
    }

    @Override
    public String toString() {
        return "child-toString";
    }

    @Override
    public int hashCode() {
        return 42;
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj;
    }
}
