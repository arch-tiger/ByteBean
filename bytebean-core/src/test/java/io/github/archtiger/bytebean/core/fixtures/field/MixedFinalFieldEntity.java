package io.github.archtiger.bytebean.core.fixtures.field;

/**
 * 分片决策夹具：30 个字段（10 可写 + 20 final）。
 * <p>
 * getter 单片体 24 + 9 × 30 = 294 未超 325，setter 单片体 25 + 11 × 30 = 355 超 325，
 * 用于验证 get / set 各自独立决定是否分片。
 *
 * @author ByteBean Dev
 */
public class MixedFinalFieldEntity {

    public int w0;

    public int w1;

    public int w2;

    public int w3;

    public int w4;

    public int w5;

    public int w6;

    public int w7;

    public int w8;

    public int w9;

    private final int f0 = 0;

    private final int f1 = 0;

    private final int f2 = 0;

    private final int f3 = 0;

    private final int f4 = 0;

    private final int f5 = 0;

    private final int f6 = 0;

    private final int f7 = 0;

    private final int f8 = 0;

    private final int f9 = 0;

    private final int f10 = 0;

    private final int f11 = 0;

    private final int f12 = 0;

    private final int f13 = 0;

    private final int f14 = 0;

    private final int f15 = 0;

    private final int f16 = 0;

    private final int f17 = 0;

    private final int f18 = 0;

    private final int f19 = 0;
}
