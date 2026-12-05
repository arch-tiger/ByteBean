package com.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 100 参数构造器基准夹具（JMH 用例 PF-003）。
 * <p>
 * 构造器接收 100 个 {@code int} 参数，用于横向对比直接调用、传统反射、Hutool ReflectUtil、
 * VarHandle、MethodHandle、ByteBean {@code ConstructorAccessors} 六类实例化方式的开销。
 * 字段仅保留参数个数与累加和，用于确认参数确实传入；字段为 public，便于基准结果校验。
 * 本类不含其他构造器，保证「参数类型数组 → 索引」映射唯一。
 */
public class Constructor100Entity {

    /** 传入参数个数，用于确认 100 个参数全部进入构造器。 */
    public final int parameterCount;

    /** 全部参数的累加和，用于确认参数值按序传入（1 + 2 + ... + 100 = 5050）。 */
    public final int sum;

    /**
     * 接收 100 个 int 参数的构造器。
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
     * @param p12 第 12 个参数
     * @param p13 第 13 个参数
     * @param p14 第 14 个参数
     * @param p15 第 15 个参数
     * @param p16 第 16 个参数
     * @param p17 第 17 个参数
     * @param p18 第 18 个参数
     * @param p19 第 19 个参数
     * @param p20 第 20 个参数
     * @param p21 第 21 个参数
     * @param p22 第 22 个参数
     * @param p23 第 23 个参数
     * @param p24 第 24 个参数
     * @param p25 第 25 个参数
     * @param p26 第 26 个参数
     * @param p27 第 27 个参数
     * @param p28 第 28 个参数
     * @param p29 第 29 个参数
     * @param p30 第 30 个参数
     * @param p31 第 31 个参数
     * @param p32 第 32 个参数
     * @param p33 第 33 个参数
     * @param p34 第 34 个参数
     * @param p35 第 35 个参数
     * @param p36 第 36 个参数
     * @param p37 第 37 个参数
     * @param p38 第 38 个参数
     * @param p39 第 39 个参数
     * @param p40 第 40 个参数
     * @param p41 第 41 个参数
     * @param p42 第 42 个参数
     * @param p43 第 43 个参数
     * @param p44 第 44 个参数
     * @param p45 第 45 个参数
     * @param p46 第 46 个参数
     * @param p47 第 47 个参数
     * @param p48 第 48 个参数
     * @param p49 第 49 个参数
     * @param p50 第 50 个参数
     * @param p51 第 51 个参数
     * @param p52 第 52 个参数
     * @param p53 第 53 个参数
     * @param p54 第 54 个参数
     * @param p55 第 55 个参数
     * @param p56 第 56 个参数
     * @param p57 第 57 个参数
     * @param p58 第 58 个参数
     * @param p59 第 59 个参数
     * @param p60 第 60 个参数
     * @param p61 第 61 个参数
     * @param p62 第 62 个参数
     * @param p63 第 63 个参数
     * @param p64 第 64 个参数
     * @param p65 第 65 个参数
     * @param p66 第 66 个参数
     * @param p67 第 67 个参数
     * @param p68 第 68 个参数
     * @param p69 第 69 个参数
     * @param p70 第 70 个参数
     * @param p71 第 71 个参数
     * @param p72 第 72 个参数
     * @param p73 第 73 个参数
     * @param p74 第 74 个参数
     * @param p75 第 75 个参数
     * @param p76 第 76 个参数
     * @param p77 第 77 个参数
     * @param p78 第 78 个参数
     * @param p79 第 79 个参数
     * @param p80 第 80 个参数
     * @param p81 第 81 个参数
     * @param p82 第 82 个参数
     * @param p83 第 83 个参数
     * @param p84 第 84 个参数
     * @param p85 第 85 个参数
     * @param p86 第 86 个参数
     * @param p87 第 87 个参数
     * @param p88 第 88 个参数
     * @param p89 第 89 个参数
     * @param p90 第 90 个参数
     * @param p91 第 91 个参数
     * @param p92 第 92 个参数
     * @param p93 第 93 个参数
     * @param p94 第 94 个参数
     * @param p95 第 95 个参数
     * @param p96 第 96 个参数
     * @param p97 第 97 个参数
     * @param p98 第 98 个参数
     * @param p99 第 99 个参数
     * @param p100 第 100 个参数
     */
    public Constructor100Entity(
            int p1, int p2, int p3, int p4, int p5, int p6, int p7, int p8, int p9, int p10,
            int p11, int p12, int p13, int p14, int p15, int p16, int p17, int p18, int p19, int p20,
            int p21, int p22, int p23, int p24, int p25, int p26, int p27, int p28, int p29, int p30,
            int p31, int p32, int p33, int p34, int p35, int p36, int p37, int p38, int p39, int p40,
            int p41, int p42, int p43, int p44, int p45, int p46, int p47, int p48, int p49, int p50,
            int p51, int p52, int p53, int p54, int p55, int p56, int p57, int p58, int p59, int p60,
            int p61, int p62, int p63, int p64, int p65, int p66, int p67, int p68, int p69, int p70,
            int p71, int p72, int p73, int p74, int p75, int p76, int p77, int p78, int p79, int p80,
            int p81, int p82, int p83, int p84, int p85, int p86, int p87, int p88, int p89, int p90,
            int p91, int p92, int p93, int p94, int p95, int p96, int p97, int p98, int p99, int p100) {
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
