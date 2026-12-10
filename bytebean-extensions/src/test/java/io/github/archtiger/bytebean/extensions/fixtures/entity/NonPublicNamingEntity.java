package io.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 非 public 与 static 命名入口夹具，验证视图按权限和实例维度过滤。
 */
public class NonPublicNamingEntity {

    protected String getProtected() {
        return "";
    }

    String getPackagePrivate() {
        return "";
    }

    private String getPrivate() {
        return "";
    }

    public static String getStatic() {
        return "static";
    }

    protected void setProtected(String value) {
    }

    void setPackagePrivate(String value) {
    }

    private void setPrivate(String value) {
    }

    public static void setStatic(String value) {
    }

    public static String staticAccessor() {
        return "static";
    }
}
