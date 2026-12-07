package com.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 10 参数构造器基准夹具（JMH 用例 PF-003）。
 * <p>
 * 构造器接收 10 个 {@code int} 参数，用于比较直接调用、传统反射、Hutool ReflectUtil、
 * MethodHandle 与 ByteBean {@code ConstructorAccessors} 的实例化开销。
 * 字段仅保留参数个数与累加和，用于确认参数确实传入；字段为 public，便于基准消费实例状态。
 * 本类不含其他构造器，保证「参数类型数组 → 索引」映射唯一。
 */
public class Constructor10Entity {

    /** 传入参数个数，用于确认 10 个参数全部进入构造器。 */
    public final int parameterCount;

    /** 全部参数的累加和，用于确认参数值按序传入。 */
    public final int sum;

    /**
     * 接收 10 个 int 参数的构造器。
     *
     * @param p1 第 1 个参数
     */
    public Constructor10Entity(int p1, int p2, int p3, int p4, int p5, int p6, int p7, int p8, int p9, int p10) {
        this.parameterCount = 10;
        this.sum = p1 + p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9 + p10;
    }
}
