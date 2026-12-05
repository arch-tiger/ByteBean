package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 命名规则边界夹具：覆盖 get/is/set 前缀长度、返回类型、参数数量、可见性与 static 维度。
 */
public class NamingBoundaryEntity {

    private String x;

    public String getX() {
        return x;
    }

    public void setX(String value) {
        this.x = value;
    }

    // 长度恰为 3，不符合 getXxx 规则
    public String get() {
        return "";
    }

    public boolean isY() {
        return true;
    }

    // is 前缀但返回 String，不算 getter
    public String isZ() {
        return "";
    }

    // is 前缀但返回 Boolean 包装类型，不算 getter
    public Boolean isW() {
        return true;
    }

    // 长度恰为 2，不符合 isXxx 规则
    public boolean is() {
        return false;
    }

    // 有参 getXxx，不算 getter
    public String getName(String suffix) {
        return suffix;
    }

    public void setA(String value) {
    }

    // 长度恰为 3，不符合 setXxx 规则
    public void set() {
    }

    // 0 参 setXxx，不算 setter
    public void setB() {
    }

    // 2 参 setXxx，不算 setter
    public void setC(String first, String second) {
    }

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

    public static void setStatic(String value) {
    }
}
