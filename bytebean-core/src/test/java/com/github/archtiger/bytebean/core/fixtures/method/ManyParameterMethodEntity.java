package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 夹具 L：声明 11 个 int 参数的求和方法，用于验证参数数量跨过 10 个特化分支边界后的通用调用。
 */
public class ManyParameterMethodEntity {

    /**
     * 返回 11 个参数之和。
     *
     * @param p1  第 1 个参数
     * @param p2  第 2 个参数
     * @param p3  第 3 个参数
     * @param p4  第 4 个参数
     * @param p5  第 5 个参数
     * @param p6  第 6 个参数
     * @param p7  第 7 个参数
     * @param p8  第 8 个参数
     * @param p9  第 9 个参数
     * @param p10 第 10 个参数
     * @param p11 第 11 个参数
     * @return 11 个参数之和
     */
    public int sumEleven(int p1, int p2, int p3, int p4, int p5, int p6, int p7, int p8, int p9, int p10, int p11) {
        return p1 + p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9 + p10 + p11;
    }
}
