package io.github.archtiger.bytebean.core.fixtures.field;

/**
 * 分片决策夹具：24 个字段（20 可写 + 4 final）。
 * <p>
 * 按真实字节，getter 单片体 316 未超 325，setter 仅覆盖 20 个可写字段、单片体 368 超 325，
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

    public int w10;

    public int w11;

    public int w12;

    public int w13;

    public int w14;

    public int w15;

    public int w16;

    public int w17;

    public int w18;

    public int w19;

    private final int f0 = 0;

    private final int f1 = 0;

    private final int f2 = 0;

    private final int f3 = 0;
}
