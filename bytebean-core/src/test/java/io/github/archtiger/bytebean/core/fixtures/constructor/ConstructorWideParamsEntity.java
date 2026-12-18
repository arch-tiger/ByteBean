package io.github.archtiger.bytebean.core.fixtures.constructor;

import lombok.Getter;

/**
 * EB-020 夹具：4 个构造器，每个含 9 个参数。
 * <p>
 * `newInstance` 单片体估算超过内联阈值，且按任一候选片宽拆分后叶子体仍超过阈值，
 * 分片决策对全部候选判定无效，回退为单片 tableswitch；对外行为与分片无关。
 */
@Getter
public class ConstructorWideParamsEntity {

    private final int kind;
    private final int total;

    public ConstructorWideParamsEntity(int p1, int p2, int p3, int p4, int p5,
                                       int p6, int p7, int p8, int p9) {
        this.kind = 0;
        this.total = p1 + p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9;
    }

    public ConstructorWideParamsEntity(long p1, long p2, long p3, long p4, long p5,
                                       long p6, long p7, long p8, long p9) {
        this.kind = 1;
        this.total = (int) (p1 + p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9);
    }

    public ConstructorWideParamsEntity(float p1, float p2, float p3, float p4, float p5,
                                       float p6, float p7, float p8, float p9) {
        this.kind = 2;
        this.total = (int) (p1 + p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9);
    }

    public ConstructorWideParamsEntity(String p1, String p2, String p3, String p4, String p5,
                                       String p6, String p7, String p8, String p9) {
        this.kind = 3;
        this.total = p1.length() + p2.length() + p3.length() + p4.length() + p5.length()
                + p6.length() + p7.length() + p8.length() + p9.length();
    }
}
