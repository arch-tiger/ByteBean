package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 无参构造器基准夹具（构造器域无参构造横向对比）。
 * <p>
 * 仅声明隐式等价的 public 无参构造器，用于比较直接调用、传统反射、MethodHandle、
 * ReflectASM {@code ConstructorAccess} 与 ByteBean {@code ConstructorAccessors} 的实例化开销。
 * ReflectASM 的 {@code ConstructorAccess} 只支持无参构造，故无参场景是该库唯一可接入的构造器对比点。
 * 字段 {@code sum} 供基准回读消费，阻止 JIT 把构造过程标量替换成近乎零成本。
 */
public class ConstructorNoArgEntity {

    /** 构造时写入的固定状态值，仅用于确认实例确实创建并回读消费。 */
    public final int sum;

    /** 创建实例并写入可回读的状态字段。 */
    public ConstructorNoArgEntity() {
        this.sum = 1;
    }
}
