package io.github.archtiger.bytebean.benchmarks.core.threshold;

import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.FieldManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 字段域阈值两侧的构建 / 首次调用成本（JMH 用例 PF-019）。
 * <p>
 * 单次测量模式（{@link Mode#SingleShotTime}）：每次调用都重新生成一个目标类，因此测的是
 * 「一次冷构建」而不是稳态吞吐。四条被测点逐层叠加，差值即各层成本：
 * <ul>
 *   <li>{@code targetOnly}：仅 ByteBuddy 生成目标类，作为扣除项；</li>
 *   <li>{@code bytecodeInvoker}：目标类 + 字节码访问器生成与实例化；</li>
 *   <li>{@code handleInvoker}：目标类 + VarHandle 回退访问器构建；</li>
 *   <li>{@code bytecodeFirstCall} / {@code handleFirstCall}：在上述基础上再执行一次末端字段读。</li>
 * </ul>
 * N 取阈值以内与阈值以上各两档：阈值以上字节码访问器为 null，{@code bytecodeInvoker} 只含目标类生成成本，
 * 报告必须把这两行与阈值以内行分开解读。分片开关同字段域基准，两种配置分两次 JVM 运行。
 * <p>
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.SingleShotTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3)
@Measurement(iterations = 5)
@Fork(1)
@State(Scope.Benchmark)
public class ShardBuildCostBenchmark {

    /** 全局自增序号：拼入动态类名，避免同一 JVM 内 INJECTION 重复注入同类名。 */
    private static final AtomicInteger CLASS_SEQ = new AtomicInteger();

    /** 规模点：50 / 450 在阈值以内，1000 / 5000 在阈值以上（生产走回退）。 */
    @Param({"50", "450", "1000", "5000"})
    public int fieldCount;

    /** 供汇总输出的分片状态；由 setup 探测，基准方法不再重复生成。 */
    private String shardState;

    /**
     * 探测默认配置下该规模点是否分片，只用于打印。
     */
    @Setup
    public void setup() {
        final Class<?> entityClass = generateFieldClass(fieldCount);
        final FieldInvoker invoker = FieldByteCodeInvoker.of(entityClass).orElseThrow();
        int leaves = 0;
        if (invoker != null) {
            for (Method method : invoker.getClass().getDeclaredMethods()) {
                if (method.getName().startsWith("bytebean$fieldget$")) {
                    leaves++;
                }
            }
        }
        shardState = "getLeaves=" + leaves;
        System.out.println("[PF-019][build] N=" + fieldCount + " " + shardState);
    }

    /** 仅生成目标类。 */
    @Benchmark
    public void targetOnly(Blackhole blackhole) {
        blackhole.consume(generateFieldClass(fieldCount));
    }

    /** 目标类 + 字节码访问器（命中阈值以上时访问器为 null）。 */
    @Benchmark
    public void bytecodeInvoker(Blackhole blackhole) {
        blackhole.consume(FieldByteCodeInvoker.of(generateFieldClass(fieldCount)).orElseThrow());
    }

    /** 目标类 + VarHandle 回退访问器。 */
    @Benchmark
    public void handleInvoker(Blackhole blackhole) {
        blackhole.consume(FieldVarHandleInvoker.of(generateFieldClass(fieldCount)).orElseThrow());
    }

    /** 字节码路径冷启动：构建后再做一次末端字段读。 */
    @Benchmark
    public void bytecodeFirstCall(Blackhole blackhole) {
        final Class<?> entityClass = generateFieldClass(fieldCount);
        final FieldInvoker invoker = FieldByteCodeInvoker.of(entityClass).orElseThrow();
        blackhole.consume(invoker == null ? -1 : invoker.getInt(fieldCount - 1, newInstance(entityClass)));
    }

    /** 回退路径冷启动：构建后再做一次末端字段读。 */
    @Benchmark
    public void handleFirstCall(Blackhole blackhole) {
        final Class<?> entityClass = generateFieldClass(fieldCount);
        final FieldInvoker invoker = FieldVarHandleInvoker.of(entityClass).orElseThrow();
        blackhole.consume(invoker.getInt(fieldCount - 1, newInstance(entityClass)));
    }

    /** 生成拥有 N 个 public int 字段的动态类。 */
    private static Class<?> generateFieldClass(int fieldCount) {
        final String className = "io.github.archtiger.bytebean.benchmarks.gen.BuildCostField"
                + fieldCount + "$" + CLASS_SEQ.incrementAndGet();
        DynamicType.Builder<?> builder = new ByteBuddy().subclass(Object.class).name(className);
        for (int i = 0; i < fieldCount; i++) {
            builder = builder.defineField("field" + i, int.class, FieldManifestation.PLAIN, Visibility.PUBLIC);
        }
        return builder.make()
                .load(ShardBuildCostBenchmark.class.getClassLoader(),
                        ClassLoadingStrategy.Default.INJECTION)
                .getLoaded();
    }

    /** 实例化动态类。 */
    private static Object newInstance(Class<?> type) {
        try {
            return type.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot instantiate " + type.getName(), e);
        }
    }
}
