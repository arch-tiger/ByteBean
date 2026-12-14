package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.degrade;

import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.dynamic.scaffold.subclass.ConstructorStrategy;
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

import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 构造器域降级评分校准基准（JMH 用例 PF-005）。
 * <p>
 * 以「构造器数 N × 每构造器参数数 K」为规模点，在同一动态生成类上分别建立
 * {@link ConstructorByteCodeInvoker}（字节码路径）与 {@link ConstructorHandleInvoker}（回退路径），
 * 用完全相同的参数数组与末端构造器索引测量单次实例化耗时。
 * <p>
 * generator 内部持有体积预算评分阈值 {@code CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD = 0.12}，
 * 超过该值时 {@code ConstructorByteCodeInvoker.of()} 正常返回 null——这是生产环境的正确降级行为。
 * 本基准接受 generator 的降级结果，BYTECODE 路径在阈值以上返回哨兵值 {@code -1}，
 * 绘图与加速比必须剔除该值；校准运行按用例文档临时放开阈值，使全量规模点可测。
 * <p>
 * 动态类使用 {@link ConstructorStrategy.Default#NO_CONSTRUCTORS} 关闭 Byte Buddy 的
 * 隐式无参构造器，精确控制构造器总数为 N；首参从引用类型池轮换保证签名唯一
 * （池大小 24，因此 N 上限 24），其余参数固定为 int。
 * <p>
 * 判定标准见 {@code docs/core/性能基准/ConstructorInvokerDegradeScoreJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Thread)
public class ConstructorInvokerDegradeScoreBenchmark {

    /** 全局自增序号：拼入动态类名，避免同一 JVM 内 INJECTION 重复注入同类名。 */
    private static final AtomicInteger CLASS_SEQ = new AtomicInteger();

    /**
     * 构造器签名唯一性类型池；全为引用类型，使首参可统一传 null，
     * 不必按参数类型准备不同实参。池大小 24，因此规模点 N 不得超过 24。
     */
    private static final Class<?>[] PARAM_TYPE_POOL = {
            Object.class, String.class, Integer.class, Long.class,
            Float.class, Double.class, Boolean.class, Byte.class,
            Short.class, Character.class, Number.class, CharSequence.class,
            StringBuilder.class, StringBuffer.class, java.util.List.class, java.util.Map.class,
            java.util.Set.class, java.util.Collection.class, java.io.Serializable.class, Comparable.class,
            Cloneable.class, Iterable.class, java.util.Iterator.class, java.util.Enumeration.class
    };

    /**
     * 规模点，格式为 {@code NxK}。
     * N 取 {1, 5, 10, 15, 20}（受签名唯一性类型池约束上限 24）；
     * K 取 1~200 密集覆盖，完整跑出 score ≈ 0.001 到 ≈ 0.68 的性能曲线。
     */
    @Param({
            "1x1", "1x20", "1x40", "1x60", "1x80", "1x100", "1x150", "1x200",
            "5x1", "5x20", "5x40", "5x60", "5x80", "5x100", "5x150", "5x200",
            "10x1", "10x20", "10x40", "10x60", "10x80", "10x100", "10x150", "10x200",
            "15x1", "15x20", "15x40", "15x50", "15x60", "15x80", "15x100", "15x150", "15x200",
            "20x1", "20x20", "20x30", "20x40", "20x60", "20x80", "20x100", "20x150", "20x200"
    })
    public String scale;

    /**
     * 该规模点的体积预算分值，口径与 generator 判定降级时完全一致。
     * <p>
     * 供 {@code BenchmarkShardParallelRunner} 画曲线时作横轴使用，基准类自己不参与计算。
     *
     * @param scale 规模点，格式 NxK（N 个构造器，每个 K 个参数）
     * @return 体积预算分值
     */
    public static double budgetScore(String scale) {
        final String[] parts = scale.split("x");
        final int constructorCount = Integer.parseInt(parts[0]);
        final int totalParamCount = constructorCount * Integer.parseInt(parts[1]);
        return ByteCodeBudgetScore.constructorByteCodeBudgetScore(constructorCount, totalParamCount);
    }

    /** 当前规模点的构造器数量。 */
    private int constructorCount;

    /** 当前规模点每个构造器的参数数量。 */
    private int paramCount;

    /** 字节码路径访问器；generator 降级时为 null，BYTECODE 基准自动跳过。 */
    private ConstructorByteCodeInvoker byteCodeInvoker;

    /** MethodHandle 回退路径访问器，所有规模点都可建立。 */
    private ConstructorHandleInvoker handleInvoker;

    /** 两条路径共用的参数数组，避免基准方法内构造临时对象。 */
    private Object[] arguments;

    /** 取末端索引以覆盖 tableswitch 的最宽分派分支。 */
    private int targetIndex;

    /**
     * 按规模点生成动态类并初始化两条访问路径。
     * <p>
     * generator 降级（score > 0.12）时 byteCodeInvoker 为 null，这是正常现象，不抛异常；
     * 只有硬约束失败（ASM 异常、类装载失败、估算体积 > 64KB）才是真问题。
     *
     * @throws IllegalStateException 动态类生成失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() {
        final String[] parts = scale.split("x");
        constructorCount = Integer.parseInt(parts[0]);
        paramCount = Integer.parseInt(parts[1]);

        final Class<?> entityClass = generateConstructorClass(constructorCount, paramCount);
        byteCodeInvoker = ConstructorByteCodeInvoker.of(entityClass);
        // generator 降级是生产正确行为，接受 null
        handleInvoker = ConstructorHandleInvoker.of(entityClass);

        // 首参对应引用类型，传 null 可命中全部构造器；其余 int 参数统一装箱为 Integer
        arguments = new Object[paramCount];
        Arrays.fill(arguments, 1, paramCount, 42);
        targetIndex = constructorCount - 1;
    }

    /** 降级不可测哨兵值；绘图与加速比计算必须剔除该值。 */
    private static final double DEGRADED = -1D;

    /**
     * PF-005-01：字节码路径单次实例化。
     * <p>
     * generator 降级（score > 0.12）时返回 {@link #DEGRADED}，不产生耗时数据。
     *
     * @param blackhole 消费创建出的实例，阻止构造调用被优化消除
     * @return 已执行标记；降级时返回哨兵值
     */
    @Benchmark
    public double byteCode(Blackhole blackhole) {
        if (byteCodeInvoker == null) {
            return DEGRADED;
        }
        blackhole.consume(byteCodeInvoker.newInstance(targetIndex, arguments));
        return 1D;
    }

    /**
     * PF-005-02：MethodHandle 回退路径单次实例化。
     *
     * @param blackhole 消费创建出的实例，阻止构造调用被优化消除
     * @return 已执行标记
     */
    @Benchmark
    public double methodHandle(Blackhole blackhole) {
        blackhole.consume(handleInvoker.newInstance(targetIndex, arguments));
        return 1D;
    }

    /**
     * 生成拥有 N 个 public 构造器、每个构造器 K 个参数的动态类。
     * <p>
     * 使用 {@code NO_CONSTRUCTORS} 策略精确控制数量；首参从引用类型池轮换保证签名唯一，
     * 其余参数固定为 int，覆盖拆箱成本上界。构造器体只调用 {@code super()}。
     *
     * @param constructorCount 构造器数量（≤ 24，受签名唯一性类型池约束）
     * @param paramCount       每个构造器的参数数量（≥ 1）
     * @return 新生成的 Class 对象
     */
    private static Class<?> generateConstructorClass(int constructorCount, int paramCount) {
        if (constructorCount > PARAM_TYPE_POOL.length) {
            throw new IllegalArgumentException("构造器数量不得超过签名唯一性类型池大小 "
                    + PARAM_TYPE_POOL.length + ": " + constructorCount);
        }
        final String className = "io.github.archtiger.bytebean.benchmarks.gen.DegradeConstructor"
                + constructorCount + "x" + paramCount + "$" + CLASS_SEQ.incrementAndGet();

        DynamicType.Builder<?> builder = new ByteBuddy()
                .subclass(Object.class, ConstructorStrategy.Default.NO_CONSTRUCTORS)
                .name(className);
        for (int i = 0; i < constructorCount; i++) {
            final Class<?>[] paramTypes = new Class<?>[paramCount];
            paramTypes[0] = PARAM_TYPE_POOL[i % PARAM_TYPE_POOL.length];
            Arrays.fill(paramTypes, 1, paramCount, int.class);
            try {
                builder = builder.defineConstructor(Visibility.PUBLIC)
                        .withParameters(paramTypes)
                        .intercept(MethodCall.invoke(Object.class.getDeclaredConstructor()));
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException("Object.class has no no-arg constructor", e);
            }
        }
        return builder.make()
                .load(ConstructorInvokerDegradeScoreBenchmark.class.getClassLoader(),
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
        org.openjdk.jmh.Main.main(new String[]{ConstructorInvokerDegradeScoreBenchmark.class.getName()});
    }
}
