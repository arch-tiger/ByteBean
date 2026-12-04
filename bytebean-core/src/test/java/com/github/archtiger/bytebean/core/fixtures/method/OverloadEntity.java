package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 夹具 F：重载方法集合，用于验证按方法名 + 参数类型精确匹配。
 */
public class OverloadEntity {

    /** 单参 int 重载。 */
    public String process(int value) {
        return "int:" + value;
    }

    /** 单参 String 重载。 */
    public String process(String value) {
        return "string:" + value;
    }

    /** 双参重载。 */
    public String process(int value, String suffix) {
        return "int-string:" + value + suffix;
    }
}
