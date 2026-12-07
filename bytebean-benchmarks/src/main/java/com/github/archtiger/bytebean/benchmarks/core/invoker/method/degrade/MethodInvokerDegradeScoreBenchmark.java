package com.github.archtiger.bytebean.benchmarks.core.invoker.method.degrade;

import com.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import com.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.MethodManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.StubMethod;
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

import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 方法域降级评分校准基准（JMH 用例 PF-004）。
 * <p>
 * 以「方法数 N × 每方法参数数 K」为规模点，在同一动态生成类上分别建立
 * {@link MethodByteCodeInvoker}（字节码路径）与 {@link MethodHandleInvoker}（回退路径），
 * 用完全相同的实例、参数数组与末端方法索引测量单次调用耗时。
 * <p>
 * generator 内部持有体积预算评分阈值 {@code BYTE_CODE_BUDGET_SCORE_THRESHOLD = 0.13}，
 * 超过该值时 {@code MethodByteCodeInvoker.of()} 正常返回 null——这是生产环境的正确降级行为。
 * 本基准接受 generator 的降级结果，BYTECODE 路径在阈值以上自动不可测，
 * 曲线直接展示：阈值左侧 BYTECODE 平缓、阈值以上 BYTECODE 不可测、Handle 路径全程稳定。
 * <p>
 * 参数数 K 取 0 / 5 / 20：K=0 让所有规模点 score 较低（N=600 时 score≈0.11），全不降级；
 * K=5 让 N≥150 跨过阈值（score≈0.16），直接展示阈值两侧的性能变化；
 * K=20 覆盖 MethodHandle 路径超过 10 参时 invokeWithArguments 的扁平数组分支，该历史问题已修复。
 * <p>
 * 判定标准见 {@code docs/core/性能基准/MethodInvokerDegradeScoreJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@State(Scope.Thread)
public class MethodInvokerDegradeScoreBenchmark {

    /**
     * 全局自增序号：拼入动态类名，避免同一 JVM 内 INJECTION 重复注入同类名。
     */
    private static final AtomicInteger CLASS_SEQ = new AtomicInteger();

    /**
     * 规模点，格式为 {@code NxK}。
     * N 取 10~1000 的密集连续区间，每档配 K=0 和 K=5 两组：
     * K=0 让 score 较低（N=1000 时 score≈0.19），K=5 推高 score（N=1000 时 score≈1.03，接近预算边界）。
     * 另补 {@code 10x20} 覆盖超过 10 参的回退分支；该规模点体积估算远低于 64KB，不会产生 MethodTooLargeException。
     * 跑完后两条曲线的拐点位置直接给出阈值决策依据。
     */
    @Param({
            "10x0", "10x5", "10x20",
            "20x0", "20x5",
            "30x0", "30x5",
            "40x0", "40x5",
            "50x0", "50x5",
            "100x0", "100x5",
            "110x5", "120x5", "130x5", "140x5",
            "150x0", "150x5",
            "200x0", "200x5",
            "250x0", "250x5",
            "300x0", "300x5",
            "350x0", "350x5",
            "400x0", "400x5",
            "450x0", "450x5",
            "500x0", "500x5",
            "550x0", "550x5",
            "600x0", "600x5",
            "650x0", "650x5",
            "700x0", "700x5",
            "750x0", "750x5",
            "800x0", "800x5",
            "1000x0", "1000x5"
    })
    public String scale;

    /**
     * 该规模点的体积预算分值，口径与 generator 判定降级时完全一致。
     * <p>
     * 供 {@code BenchmarkShardParallelRunner} 画曲线时作横轴使用，基准类自己不参与计算。
     *
     * @param scale 规模点，格式 NxK（N 个方法，每个 K 个参数）
     * @return 体积预算分值
     */
    public static double budgetScore(String scale) {
        final String[] parts = scale.split("x");
        final int methodCount = Integer.parseInt(parts[0]);
        final int totalParamCount = methodCount * Integer.parseInt(parts[1]);
        return ByteCodeBudgetScore.methodByteCodeBudgetScore(methodCount, totalParamCount);
    }

    /** 当前规模点的方法数量。 */
    private int methodCount;

    /** 当前规模点每个方法的参数数量。 */
    private int paramCount;

    /** 字节码路径访问器；generator 降级时为 null，BYTECODE 基准自动跳过。 */
    private MethodByteCodeInvoker byteCodeInvoker;

    /** MethodHandle 回退路径访问器，所有规模点都可建立。 */
    private MethodHandleInvoker handleInvoker;

    /** 两条路径共用的实体实例。 */
    private Object entity;

    /** 两条路径共用的参数数组，避免基准方法内构造临时对象。 */
    private Object[] arguments;

    /** 取末端索引以覆盖 tableswitch 的最宽分派分支。 */
    private int targetIndex;

    /**
     * 按规模点生成动态类并初始化两条访问路径。
     * <p>
     * generator 降级（score > 0.13）时 byteCodeInvoker 为 null，这是正常现象，不抛异常；
     * 只有硬约束失败（ASM 异常、类装载失败、估算体积 > 64KB）才是真问题。
     *
     * @throws IllegalStateException 动态类生成或实例化失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() {
        final String[] parts = scale.split("x");
        methodCount = Integer.parseInt(parts[0]);
        paramCount = Integer.parseInt(parts[1]);

        final Class<?> entityClass = generateMethodClass(methodCount, paramCount);
        byteCodeInvoker = MethodByteCodeInvoker.of(entityClass);
        // generator 降级是生产正确行为，接受 null
        handleInvoker = MethodHandleInvoker.of(entityClass);
        try {
            entity = entityClass.getDeclaredConstructor().newInstance();
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new IllegalStateException("Cannot instantiate generated class at scale " + scale, e);
        }

        // 参数统一装箱为 Integer：两条路径都走同一 Object[]，模拟真实调用方的通用入参形态
        arguments = new Object[paramCount];
        Arrays.fill(arguments, 42);
        targetIndex = methodCount - 1;
    }

    /**
     * PF-004-01：字节码路径单次调用。
     * <p>
     * generator 降级（score > 0.13）时 byteCodeInvoker 为 null，本方法直接跳过调用。
     *
     * @param blackhole 消费调用返回值，避免 JIT 消除分派调用
     */
    @Benchmark
    public void byteCode(Blackhole blackhole) {
        if (byteCodeInvoker != null) {
            blackhole.consume(byteCodeInvoker.invoke(targetIndex, entity, arguments));
        }
    }

    /**
     * PF-004-02：MethodHandle 回退路径单次调用。
     *
     * @param blackhole 消费调用返回值，避免 JIT 消除分派调用
     */
    @Benchmark
    public void methodHandle(Blackhole blackhole) {
        blackhole.consume(handleInvoker.invoke(targetIndex, entity, arguments));
    }

    /**
     * 生成拥有 N 个 public void 方法、每个方法 K 个 int 参数的动态类。
     * <p>
     * 参数使用 primitive int 覆盖评分模型的每参数 10 字节上界；方法体为空，
     * 保证两条路径的测量差异只来自分派方式而非成员实现。
     *
     * @param methodCount 方法数量
     * @param paramCount  每个方法的参数数量
     * @return 新生成的 Class 对象
     */
    private static Class<?> generateMethodClass(int methodCount, int paramCount) {
        final String className = "com.github.archtiger.bytebean.benchmarks.gen.DegradeMethod"
                + methodCount + "x" + paramCount + "$" + CLASS_SEQ.incrementAndGet();

        DynamicType.Builder<?> builder = new ByteBuddy().subclass(Object.class).name(className);
        for (int i = 0; i < methodCount; i++) {
            // 每次循环重建参数类型数组，避免 ByteBuddy 持有共享可变数组
            final Class<?>[] paramTypes = new Class<?>[paramCount];
            Arrays.fill(paramTypes, int.class);
            builder = builder.defineMethod("do" + i, void.class, MethodManifestation.PLAIN, Visibility.PUBLIC)
                    .withParameters(paramTypes)
                    .intercept(StubMethod.INSTANCE);
        }
        return builder.make()
                // INJECTION：直接注入当前 ClassLoader，确保与目标类处于同一 unnamed module
                .load(MethodInvokerDegradeScoreBenchmark.class.getClassLoader(),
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
        org.openjdk.jmh.Main.main(new String[]{MethodInvokerDegradeScoreBenchmark.class.getName()});
    }
}
