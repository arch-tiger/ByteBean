package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 50 参数构造器基准夹具（JMH 用例 PF-003）。
 * <p>
 * 构造器接收 50 个 {@code int} 参数，用于比较直接调用、传统反射、
 * MethodHandle 与 ByteBean {@code ConstructorAccessors} 的实例化开销。
 * 字段仅保留参数个数与累加和，用于确认参数确实传入；字段为 public，便于基准消费实例状态。
 * 本类不含其他构造器，保证「参数类型数组 → 索引」映射唯一。
 */
public class Constructor50Entity {

    /** 传入参数个数，用于确认 50 个参数全部进入构造器。 */
    public final int parameterCount;

    /** 全部参数的累加和，用于确认参数值按序传入。 */
    public final int sum;

    /**
     * 接收 50 个 int 参数的构造器。
     *
     * @param p1 第 1 个参数
     */
    public Constructor50Entity(int p1, int p2, int p3, int p4, int p5, int p6, int p7, int p8, int p9, int p10, int p11, int p12, int p13, int p14, int p15, int p16, int p17, int p18, int p19, int p20, int p21, int p22, int p23, int p24, int p25, int p26, int p27, int p28, int p29, int p30, int p31, int p32, int p33, int p34, int p35, int p36, int p37, int p38, int p39, int p40, int p41, int p42, int p43, int p44, int p45, int p46, int p47, int p48, int p49, int p50) {
        this.parameterCount = 50;
        this.sum = p1 + p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9 + p10
                + p11 + p12 + p13 + p14 + p15 + p16 + p17 + p18 + p19 + p20
                + p21 + p22 + p23 + p24 + p25 + p26 + p27 + p28 + p29 + p30
                + p31 + p32 + p33 + p34 + p35 + p36 + p37 + p38 + p39 + p40
                + p41 + p42 + p43 + p44 + p45 + p46 + p47 + p48 + p49 + p50;
    }
}
