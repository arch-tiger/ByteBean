package io.github.archtiger.bytebean.benchmarks.core.threshold;

import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.core.internal.support.algo.ByteCodeBudgetScore;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.MethodCall;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 构造器域回退阈值（{@code CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD = 0.12}）分片后回归基准（JMH 用例 PF-019）。
 * <p>
 * 动态类含 C 个三参构造器，每个参数为引用类型，签名由三进制组合保证唯一，调用时统一传 {@code null}。
 * 三参形态的评分是 {@code (47 + 56C) / 58981.5}，阈值 0.12 对应 C ≈ 125：
 * 阈值以内字节码路径可生成，阈值以上 generator 返回 null，字节码基准只返回哨兵值 {@code -1}。
 * <p>
 * 被测入口取零参调用的对偶形态 {@code newInstance(int, Object...)}，两条路径共用同一参数数组。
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
public class ConstructorShardThresholdBenchmark {

    /** 全局自增序号：拼入动态类名，避免同一 JVM 内 INJECTION 重复注入同类名。 */
    private static final AtomicInteger CLASS_SEQ = new AtomicInteger();

    /** 构造器签名唯一性类型池，全部为引用类型，调用侧统一传 null。 */
    private static final Class<?>[] PARAM_TYPE_POOL = {
            Object.class, String.class, Integer.class, Long.class,
            Float.class, Double.class, Boolean.class, Byte.class,
            Short.class, Character.class, Number.class, CharSequence.class,
            StringBuilder.class, StringBuffer.class, java.util.List.class, java.util.Map.class
    };

    /** 每个构造器的参数个数。 */
    private static final int PARAM_COUNT = 3;

    /** 两条路径共用的实参数组，全部为引用类型故传 null。 */
    private static final Object[] ARGS = new Object[PARAM_COUNT];

    /** 构造器数规模点：125 为现行阈值对应的可生成边界，126 取略超点，其上取生产实际降级区。 */
    @Param({"25", "125", "126", "200", "500", "1000", "2000"})
    public int constructorCount;

    /** 字节码路径访问器；score > 0.12 时为 null，属生产降级行为。 */
    private ConstructorInvoker byteCodeInvoker;

    /** MethodHandle 回退路径访问器，所有规模点都可建立。 */
    private ConstructorHandleInvoker handleInvoker;

    /** 末端构造器索引，覆盖最宽分派分支。 */
    private int targetIndex;

    /**
     * 生成目标类并建立两条访问路径，校验末端索引在两条路径上均可调用。
     */
    @Setup(Level.Trial)
    public void setup() {
        final Class<?> entityClass = generateConstructorClass(constructorCount);
        byteCodeInvoker = ConstructorByteCodeInvoker.of(entityClass).orElse(null);
        handleInvoker = ConstructorHandleInvoker.of(entityClass).orElseThrow();
        targetIndex = constructorCount - 1;
        if (handleInvoker.newInstance(targetIndex, ARGS) == null) {
            throw new IllegalStateException("handle constructor returned null");
        }
        if (byteCodeInvoker != null && byteCodeInvoker.newInstance(targetIndex, ARGS) == null) {
            throw new IllegalStateException("bytecode constructor returned null");
        }
        System.out.println("[PF-019][constructor] C=" + constructorCount
                + " bytecode=" + (byteCodeInvoker != null)
                + " score=" + String.format("%.4f", estimateScore(constructorCount))
                + " ctorShardLeaves=" + (byteCodeInvoker == null ? 0 : countLeaves(byteCodeInvoker)));
    }

    /** PF-019-C1：分片后字节码路径指定构造器实例化。 */
    @Benchmark
    public void byteCodeNewInstance(Blackhole blackhole) {
        blackhole.consume(byteCodeInvoker == null ? null : byteCodeInvoker.newInstance(targetIndex, ARGS));
    }

    /** PF-019-C2：MethodHandle 回退路径指定构造器实例化。 */
    @Benchmark
    public void handleNewInstance(Blackhole blackhole) {
        blackhole.consume(handleInvoker.newInstance(targetIndex, ARGS));
    }

    /** 与 generator 同源的评分口径，仅用于打印当前规模点的 score。 */
    private static double estimateScore(int constructorCount) {
        return ByteCodeBudgetScore.constructorByteCodeBudgetScore(
                constructorCount, constructorCount * PARAM_COUNT);
    }

    /** 统计生成类（隐藏类）的构造器分片叶子方法数；取不到时返回 -1。 */
    private static int countLeaves(ConstructorInvoker invoker) {
        try {
            final java.lang.reflect.Field field = ConstructorByteCodeInvoker.class
                    .getDeclaredField("constructorInvoker");
            field.setAccessible(true);
            final Object generated = field.get(invoker);
            int count = 0;
            for (Method method : generated.getClass().getDeclaredMethods()) {
                if (method.getName().startsWith("bytebean$ctor$")) {
                    count++;
                }
            }
            return count;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    /** 生成含 C 个三参构造器的动态类，签名按类型池组合保证唯一。 */
    private static Class<?> generateConstructorClass(int constructorCount) {
        final String className = "io.github.archtiger.bytebean.benchmarks.gen.ThresholdConstructor"
                + constructorCount + "$" + CLASS_SEQ.incrementAndGet();
        DynamicType.Builder<?> builder = new ByteBuddy()
                .subclass(Object.class,
                        net.bytebuddy.dynamic.scaffold.subclass.ConstructorStrategy.Default.NO_CONSTRUCTORS)
                .name(className);
        final java.lang.reflect.Constructor<?> superConstructor;
        try {
            superConstructor = Object.class.getDeclaredConstructor();
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        for (int i = 0; i < constructorCount; i++) {
            builder = builder.defineConstructor(Visibility.PUBLIC)
                    .withParameters(typesOf(i))
                    .intercept(MethodCall.invoke(superConstructor));
        }
        return builder.make()
                .load(ConstructorShardThresholdBenchmark.class.getClassLoader(),
                        ClassLoadingStrategy.Default.INJECTION)
                .getLoaded();
    }

    /** 按下标解码出该构造器的一组唯一参数类型。 */
    private static Class<?>[] typesOf(int index) {
        final List<Class<?>> types = new ArrayList<>(PARAM_COUNT);
        int code = index;
        for (int slot = 0; slot < PARAM_COUNT; slot++) {
            types.add(PARAM_TYPE_POOL[code % PARAM_TYPE_POOL.length]);
            code /= PARAM_TYPE_POOL.length;
        }
        return types.toArray(new Class<?>[0]);
    }
}
