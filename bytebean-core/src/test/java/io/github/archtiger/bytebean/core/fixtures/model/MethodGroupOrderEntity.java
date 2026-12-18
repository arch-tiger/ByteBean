package io.github.archtiger.bytebean.core.fixtures.model;

/**
 * FT-008 排序夹具：同一参数个数归类内的返回类型 / 参数类型权重与声明顺序刻意相反。
 * <p>
 * 归类内排序键为「参数类型权重 → 返回类型权重 → 视图顺序」（0 参及以上归类不比较参数类型），
 * 按声明顺序排列则结果不同，可据此判定归类内排序规则生效。
 */
public class MethodGroupOrderEntity {

    public String refFirst() {
        return "a";
    }

    public int intFirst() {
        return 1;
    }

    public String refSecond() {
        return "b";
    }

    public int intSecond() {
        return 2;
    }

    public String stringToRef(String value) {
        return value;
    }

    public long intToLong(int value) {
        return value;
    }

    public String longToRef(long value) {
        return Long.toString(value);
    }

    public String intToRef(int value) {
        return Integer.toString(value);
    }

    public String twoRef(String first, String second) {
        return first + second;
    }

    public int twoIntRef(String first, String second) {
        return first.length() + second.length();
    }

    public int twoIntInt(int first, int second) {
        return first + second;
    }
}
