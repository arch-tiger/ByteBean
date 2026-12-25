package io.github.archtiger.bytebean.benchmarks.core.threshold;

import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import io.github.archtiger.bytebean.core.internal.support.algo.ByteCodeBudgetScore;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.FixedValue;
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

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 方法域回退阈值（{@code METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD = 0.13}）分片后回归基准（JMH 用例 PF-019）。
 * <p>
 * 动态类含 M 个零参 int 方法，第 i 个方法返回 i，用于校验两条路径的局部索引一致。
 * 零参形态的评分是 {@code (53 + 11M) / 58981.5}，阈值 0.13 对应 M ≈ 692：
 * 阈值以内字节码路径可生成，阈值以上 generator 返回 null，字节码基准只返回哨兵值 {@code -1}。
 * <p>
 * 被测入口取零参定长入口 {@code intInvoke0(int, Object)}（P0 桶，不分片时为单片 tableswitch）。
 * 分片开关与字段域一致：默认按动态决策分片，{@code -Dbytebean.shard.threshold=100000} 强制不分片。
 * <p>
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 3, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodShardThresholdBenchmark {

    /** 全局自增序号：拼入动态类名，避免同一 JVM 内 INJECTION 重复注入同类名。 */
    private static final AtomicInteger CLASS_SEQ = new AtomicInteger();

    /** 降级不可测哨兵值；报告与比值必须剔除该值。 */
    private static final int DEGRADED = -1;

    /** 方法数规模点：692 为现行阈值对应的可生成边界，693 取略超点，其上取生产实际降级区。 */
    @Param({"100", "300", "500", "692", "693", "1000", "2000", "5000"})
    public int methodCount;

    /** 字节码路径访问器；score > 0.13 时为 null，属生产降级行为。 */
    private MethodInvoker byteCodeInvoker;

    /** MethodHandle 回退路径访问器，所有规模点都可建立。 */
    private MethodHandleInvoker handleInvoker;

    /** 两条路径共用的实体实例。 */
    private Object entity;

    /** 末端方法索引，覆盖最宽分派分支。 */
    private int targetIndex;

    /**
     * 生成目标类并建立两条访问路径，交叉校验末端索引命中同一方法。
     */
    @Setup(Level.Trial)
    public void setup() {
        final Class<?> entityClass = generateMethodClass(methodCount);
        byteCodeInvoker = MethodByteCodeInvoker.of(entityClass).orElseThrow();
        handleInvoker = MethodHandleInvoker.of(entityClass).orElseThrow();
        entity = newInstance(entityClass);
        targetIndex = methodCount - 1;
        final int handleValue = handleInvoker.intInvoke0(targetIndex, entity);
        if (byteCodeInvoker != null && byteCodeInvoker.intInvoke0(targetIndex, entity) != handleValue) {
            throw new IllegalStateException("bytecode/handle mismatch at index " + targetIndex);
        }
        System.out.println("[PF-019][method] M=" + methodCount
                + " bytecode=" + (byteCodeInvoker != null)
                + " score=" + String.format("%.4f", estimateScore(methodCount))
                + " accessorMethods=" + (byteCodeInvoker == null ? 0 : countAccessorMethods())
                + " p0ShardLeaves=" + (byteCodeInvoker == null ? 0 : countLeaves("bytebean$p0$")));
    }

    /** PF-019-M1：分片后字节码路径零参调用。 */
    @Benchmark
    public void byteCodeIntInvoke(Blackhole blackhole) {
        blackhole.consume(byteCodeInvoker == null ? DEGRADED : byteCodeInvoker.intInvoke0(targetIndex, entity));
    }

    /** PF-019-M2：MethodHandle 回退路径零参调用。 */
    @Benchmark
    public void handleIntInvoke(Blackhole blackhole) {
        blackhole.consume(handleInvoker.intInvoke0(targetIndex, entity));
    }

    /** 与 generator 同源的评分口径，仅用于打印当前规模点的 score。 */
    private static double estimateScore(int methodCount) {
        return ByteCodeBudgetScore.methodByteCodeBudgetScore(methodCount, 0);
    }

    /** 统计生成类的方法数。 */
    private int countAccessorMethods() {
        return byteCodeInvoker.getClass().getDeclaredMethods().length;
    }

    /** 统计指定前缀的私有分片叶子方法数。 */
    private int countLeaves(String prefix) {
        int count = 0;
        for (Method method : byteCodeInvoker.getClass().getDeclaredMethods()) {
            if (method.getName().startsWith(prefix)) {
                count++;
            }
        }
        return count;
    }

    /** 生成含 M 个零参 int 方法的动态类，第 i 个方法返回 i。 */
    private static Class<?> generateMethodClass(int methodCount) {
        final String className = "io.github.archtiger.bytebean.benchmarks.gen.ThresholdMethod"
                + methodCount + "$" + CLASS_SEQ.incrementAndGet();
        DynamicType.Builder<?> builder = new ByteBuddy().subclass(Object.class).name(className);
        for (int i = 0; i < methodCount; i++) {
            builder = builder.defineMethod("value" + i, int.class, Visibility.PUBLIC)
                    .intercept(FixedValue.value(i));
        }
        return builder.make()
                .load(MethodShardThresholdBenchmark.class.getClassLoader(),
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
