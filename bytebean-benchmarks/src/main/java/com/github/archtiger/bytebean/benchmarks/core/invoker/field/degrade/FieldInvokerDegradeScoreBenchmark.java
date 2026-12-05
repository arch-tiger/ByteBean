package com.github.archtiger.bytebean.benchmarks.core.invoker.field.degrade;

import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.FieldManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 字段数量拐点校准基准（JMH 用例 PF-006）。
 * <p>
 * 以字段数量 N 为唯一规模维度，在同一动态生成类上分别建立
 * {@link FieldByteCodeInvoker}（字节码路径）与 {@link FieldVarHandleInvoker}（回退路径），
 * 取末端字段索引覆盖 tableswitch 最宽分支，用同一实例与同一写入值测量单次读 / 写耗时。
 * <p>
 * 字段没有「每成员参数数量」维度，最宽分派方法体近似随字段数线性增长；
 * 规模点上限 465 受 core 的 {@code FIELD_SHARDING_THRESHOLD_VALUE} 约束
 * （之上字节码路径直接返回 null，不可测）。拐点两侧的 470 / 475 / 500 数据来自阈值下调前的实测，
 * 记录于性能报告。判定标准见
 * {@code docs/core/性能基准/FieldInvokerDegradeScoreJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@State(Scope.Thread)
public class FieldInvokerDegradeScoreBenchmark {

    /** 全局自增序号：拼入动态类名，避免同一 JVM 内 INJECTION 重复注入同类名。 */
    private static final AtomicInteger CLASS_SEQ = new AtomicInteger();

    /** 预装箱写入值，避免基准方法内构造临时对象。 */
    private static final Integer WRITE_VALUE = 42;

    /** 字段数规模点，密集覆盖数量阈值 465 以下的可测区间（含拐点下沿 465）。 */
    @Param({"1", "10", "50", "100", "200", "300", "350", "400", "425", "450", "455", "460", "465"})
    public int fieldCount;

    /** 字节码路径访问器。 */
    private FieldByteCodeInvoker byteCodeInvoker;

    /** VarHandle 回退路径访问器。 */
    private FieldVarHandleInvoker varHandleInvoker;

    /** 两条路径共用的实体实例。 */
    private Object entity;

    /** 末端字段索引，覆盖 tableswitch 最宽分支。 */
    private int targetIndex;

    /** 读回末端字段值的公共 VarHandle，两条写入路径共用，保证消费口径一致。 */
    private VarHandle readBackHandle;

    /**
     * 按字段数生成动态类并初始化两条访问路径；所有准备工作发生在 {@code Level.Trial}。
     *
     * @throws IllegalStateException 动态类生成、实例化失败，或字节码路径意外降级时抛出
     */
    @Setup(Level.Trial)
    public void setup() {
        final Class<?> entityClass = generateFieldClass(fieldCount);
        byteCodeInvoker = FieldByteCodeInvoker.of(entityClass);
        // 规模点已在数量阈值内，若仍降级说明生成失败，必须显式暴露而不是产出无效数据
        if (byteCodeInvoker == null) {
            throw new IllegalStateException("ByteCode invoker degraded unexpectedly at field count " + fieldCount);
        }
        varHandleInvoker = FieldVarHandleInvoker.of(entityClass);
        try {
            entity = entityClass.getDeclaredConstructor().newInstance();
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new IllegalStateException("Cannot instantiate generated class with " + fieldCount + " fields", e);
        }
        targetIndex = fieldCount - 1;
        try {
            readBackHandle = MethodHandles.privateLookupIn(entityClass, MethodHandles.lookup())
                    .findVarHandle(entityClass, "field" + targetIndex, int.class);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            throw new IllegalStateException("Cannot locate read-back field", e);
        }
    }

    /**
     * PF-006-01：字节码路径单字段读。
     *
     * @param blackhole 消费读取值
     */
    @Benchmark
    public void byteCodeGet(Blackhole blackhole) {
        blackhole.consume(byteCodeInvoker.get(targetIndex, entity));
    }

    /**
     * PF-006-02：字节码路径单字段写，随后用公共 VarHandle 读回字段状态。
     *
     * @param blackhole 消费读回值，避免 JIT 消除写操作
     */
    @Benchmark
    public void byteCodeSet(Blackhole blackhole) {
        byteCodeInvoker.set(targetIndex, entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /**
     * PF-006-03：VarHandle 回退路径单字段读。
     *
     * @param blackhole 消费读取值
     */
    @Benchmark
    public void varHandleGet(Blackhole blackhole) {
        blackhole.consume(varHandleInvoker.get(targetIndex, entity));
    }

    /**
     * PF-006-03：VarHandle 回退路径单字段写，读回口径与字节码路径一致。
     *
     * @param blackhole 消费读回值
     */
    @Benchmark
    public void varHandleSet(Blackhole blackhole) {
        varHandleInvoker.set(targetIndex, entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /**
     * 生成拥有 N 个 public int 字段的动态类。
     *
     * @param fieldCount 字段数量
     * @return 新生成的 Class 对象
     */
    private static Class<?> generateFieldClass(int fieldCount) {
        final String className = "com.github.archtiger.bytebean.benchmarks.gen.DegradeField"
                + fieldCount + "$" + CLASS_SEQ.incrementAndGet();

        DynamicType.Builder<?> builder = new ByteBuddy().subclass(Object.class).name(className);
        // 显式声明 PLAIN + PUBLIC，避免被 ByteBeanMemberResolver 当作 synthetic 过滤
        for (int i = 0; i < fieldCount; i++) {
            builder = builder.defineField("field" + i, int.class, FieldManifestation.PLAIN, Visibility.PUBLIC);
        }
        return builder.make()
                .load(FieldInvokerDegradeScoreBenchmark.class.getClassLoader(),
                        ClassLoadingStrategy.Default.INJECTION)
                .getLoaded();
    }

    /**
     * 以完整类名运行该基准，避免与其他基准互相干扰。
     *
     * @param args JMH 运行参数
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvokerDegradeScoreBenchmark.class.getName()});
    }
}
