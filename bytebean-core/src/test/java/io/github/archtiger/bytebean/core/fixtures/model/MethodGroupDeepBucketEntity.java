package io.github.archtiger.bytebean.core.fixtures.model;

/**
 * 方法归类排序夹具：3~5 参与 6 参（其余桶）的返回类型权重与声明顺序相反。
 *
 * @author ByteBean Dev
 */
public class MethodGroupDeepBucketEntity {

    public String threeRef(String a, String b, String c) {
        return a + b + c;
    }

    public int threeInt(String a, String b, String c) {
        return a.length() + b.length() + c.length();
    }

    public String fourRef(String a, String b, String c, String d) {
        return a + b + c + d;
    }

    public int fourInt(String a, String b, String c, String d) {
        return a.length() + b.length() + c.length() + d.length();
    }

    public String fiveRef(String a, String b, String c, String d, String e) {
        return a + b + c + d + e;
    }

    public int fiveInt(String a, String b, String c, String d, String e) {
        return a.length() + b.length() + c.length() + d.length() + e.length();
    }

    public String sixRef(String a, String b, String c, String d, String e, String f) {
        return a + b + c + d + e + f;
    }

    public int sixInt(String a, String b, String c, String d, String e, String f) {
        return a.length() + b.length() + c.length() + d.length() + e.length() + f.length();
    }
}
