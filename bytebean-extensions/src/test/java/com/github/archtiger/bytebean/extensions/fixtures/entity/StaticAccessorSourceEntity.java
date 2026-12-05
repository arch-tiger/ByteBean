package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 仅含 static getter/setter 的来源夹具，验证 static 方法不参与配对。
 */
public class StaticAccessorSourceEntity {

    private static String name = "static-name";

    public static String getName() {
        return name;
    }

    public static void setName(String value) {
        name = value;
    }
}
