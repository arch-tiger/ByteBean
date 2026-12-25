package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 多构造器基准夹具（单次分派对照用）。
 * <p>
 * 声明 3 个同参数类型（{@code int}）、不同参数个数（1 / 2 / 3）的构造器，
 * 使 ByteBean 裸生成类产生 tableswitch 分派（index 需路由到不同分支），
 * 用于隔离「index 取用形态（常量 vs 数组取出）」对分派成本的影响。
 * 被测点取 2 参数构造器（中间 index），覆盖最宽分支。字段 public 便于基准消费实例状态。
 */
public class ConstructorMultiEntity {

    /** 全部参数的累加和，用于确认参数值按序传入；字段 public 便于基准回读。 */
    public final int sum;

    /** 1 参数构造器。 */
    public ConstructorMultiEntity(int p1) {
        this.sum = p1;
    }

    /** 2 参数构造器（被测点，中间 index）。 */
    public ConstructorMultiEntity(int p1, int p2) {
        this.sum = p1 + p2;
    }

    /** 3 参数构造器。 */
    public ConstructorMultiEntity(int p1, int p2, int p3) {
        this.sum = p1 + p2 + p3;
    }
}
