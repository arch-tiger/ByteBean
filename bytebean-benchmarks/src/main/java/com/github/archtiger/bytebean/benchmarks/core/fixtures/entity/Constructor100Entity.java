package com.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 100 参数构造器基准夹具（JMH 用例 PF-003）。
 * <p>
 * 构造器接收 100 个 {@code int} 参数，用于比较直接调用、传统反射、Hutool ReflectUtil、
 * MethodHandle 与 ByteBean {@code ConstructorAccessors} 的实例化开销。
 * 字段仅保留参数个数与累加和，用于确认参数确实传入；字段为 public，便于基准消费实例状态。
 * 本类不含其他构造器，保证「参数类型数组 → 索引」映射唯一。
 */
public class Constructor100Entity {

    /** 传入参数个数，用于确认 100 个参数全部进入构造器。 */
    public final int parameterCount;

    /** 全部参数的累加和，用于确认参数值按序传入。 */
    public final int sum;

    /**
     * 接收 100 个 int 参数的构造器。
     *
     * @param p1 第 1 个参数
     */
    public Constructor100Entity(int p1, int p2, int p3, int p4, int p5, int p6, int p7, int p8, int p9, int p10, int p11, int p12, int p13, int p14, int p15, int p16, int p17, int p18, int p19, int p20, int p21, int p22, int p23, int p24, int p25, int p26, int p27, int p28, int p29, int p30, int p31, int p32, int p33, int p34, int p35, int p36, int p37, int p38, int p39, int p40, int p41, int p42, int p43, int p44, int p45, int p46, int p47, int p48, int p49, int p50, int p51, int p52, int p53, int p54, int p55, int p56, int p57, int p58, int p59, int p60, int p61, int p62, int p63, int p64, int p65, int p66, int p67, int p68, int p69, int p70, int p71, int p72, int p73, int p74, int p75, int p76, int p77, int p78, int p79, int p80, int p81, int p82, int p83, int p84, int p85, int p86, int p87, int p88, int p89, int p90, int p91, int p92, int p93, int p94, int p95, int p96, int p97, int p98, int p99, int p100) {
        this.parameterCount = 100;
        this.sum = p1 + p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9 + p10
                + p11 + p12 + p13 + p14 + p15 + p16 + p17 + p18 + p19 + p20
                + p21 + p22 + p23 + p24 + p25 + p26 + p27 + p28 + p29 + p30
                + p31 + p32 + p33 + p34 + p35 + p36 + p37 + p38 + p39 + p40
                + p41 + p42 + p43 + p44 + p45 + p46 + p47 + p48 + p49 + p50
                + p51 + p52 + p53 + p54 + p55 + p56 + p57 + p58 + p59 + p60
                + p61 + p62 + p63 + p64 + p65 + p66 + p67 + p68 + p69 + p70
                + p71 + p72 + p73 + p74 + p75 + p76 + p77 + p78 + p79 + p80
                + p81 + p82 + p83 + p84 + p85 + p86 + p87 + p88 + p89 + p90
                + p91 + p92 + p93 + p94 + p95 + p96 + p97 + p98 + p99 + p100;
    }
}
