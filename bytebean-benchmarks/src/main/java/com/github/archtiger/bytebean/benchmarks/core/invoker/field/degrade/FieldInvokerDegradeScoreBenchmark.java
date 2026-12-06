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
 * 以字段数量 N 为唯一规模维度（字段域没有参数数量维度），在同一动态生成类上分别建立
 * {@link FieldByteCodeInvoker}（字节码路径）与 {@link FieldVarHandleInvoker}（回退路径），
 * 取末端字段索引覆盖 tableswitch 最宽分支，用同一实例与同一写入值测量单次读 / 写耗时。
 * <p>
 * generator 内部持有数量阈值 {@code FIELD_SHARDING_THRESHOLD_VALUE = 465}，
 * 超过该值时 {@code FieldByteCodeInvoker.of()} 正常返回 null——这是生产环境的正确降级行为。
 * 本基准接受 generator 的降级结果，BYTECODE 路径在阈值上沿以上自动不可测，
 * 基准重点覆盖阈值两侧的连续区间，画出完整性能曲线后即可直接观察拐点位置。
 * <p>
 * 判定标准见 {@code docs/core/性能基准/FieldInvokerDegradeScoreJMH性能基准用例.md}。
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

    /**
     * 字段数规模点——密集连续区间 10~1000，跑出完整性能曲线后直接观察拐点位置。
     */
    @Param({"10", "20", "30", "40", "50", "100", "150", "200", "250", "300",
            "350", "400", "450", "500", "550", "600", "650", "700", "750", "800", "1000"})
    public int fieldCount;

    /** 字节码路径访问器；generator 降级（N > 465）时为 null，BYTECODE 基准自动跳过。 */
    private FieldByteCodeInvoker byteCodeInvoker;

    /** VarHandle 回退路径访问器，所有规模点都可建立。 */
    private FieldVarHandleInvoker varHandleInvoker;

    /** 两条路径共用的实体实例。 */
    private Object entity;

    /** 末端字段索引，覆盖 tableswitch 最宽分支。 */
    private int targetIndex;

    /** 读回末端字段值的公共 VarHandle，两条写入路径共用，保证消费口径一致。 */
    private VarHandle readBackHandle;

    /** 字段域体积预算评分；用 ByteCodeBudgetScore 公式计算，供报告交叉对照。 */
    private double budgetScore;

    /**
     * 按字段数生成动态类并初始化两条访问路径。
     * <p>
     * generator 降级（fieldCount > FIELD_SHARDING_THRESHOLD_VALUE）时 byteCodeInvoker 为 null，
     * 这是正常现象，不抛异常；只有硬约束失败（ASM 异常、类装载失败）才是真问题。
     *
     * @throws IllegalStateException 动态类生成或实例化失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() {
        final Class<?> entityClass = generateFieldClass(fieldCount);
        byteCodeInvoker = FieldByteCodeInvoker.of(entityClass);
        // generator 降级是生产正确行为，接受 null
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
     * <p>
     * generator 降级（fieldCount > 465）时 byteCodeInvoker 为 null，本方法直接跳过调用。
     *
     * @param blackhole 消费读取值
     */
    @Benchmark
    public void byteCodeGet(Blackhole blackhole) {
        if (byteCodeInvoker != null) {
            blackhole.consume(byteCodeInvoker.get(targetIndex, entity));
        }
    }

    /**
     * PF-006-02：字节码路径单字段写，随后用公共 VarHandle 读回字段状态。
     * <p>
     * generator 降级时直接跳过。
     *
     * @param blackhole 消费读回值，避免 JIT 消除写操作
     */
    @Benchmark
    public void byteCodeSet(Blackhole blackhole) {
        if (byteCodeInvoker != null) {
            byteCodeInvoker.set(targetIndex, entity, WRITE_VALUE);
            blackhole.consume(readBackHandle.get(entity));
        }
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
