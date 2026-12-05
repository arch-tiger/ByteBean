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
 * 规模点按 PF-004-04 的估算体积上限保护筛选：仅保留
 * {@code 53 + 11N + 10NK ≤ 65535} 的组合，避免生成期的 MethodTooLargeException 污染测量；
 * 被剔除的组合在性能报告的「跳过组合」段落登记。
 * <p>
 * 参数数 K 仅取 0~10：当前 {@link MethodHandleInvoker} 在参数超过 10 个时走
 * {@code invokeWithArguments(instance, arguments)}，把整个数组当成单个实参传入，
 * 抛 WrongMethodTypeException（core 既有缺陷）。该区间无法作为回退基线，
 * 已从规模矩阵剔除并登记为用例例外，待 core 修复后再补测。
 * <p>
 * 每个规模点的 {@link ByteCodeBudgetScore#methodByteCodeBudgetScore(int, int)} 评分与
 * 两条路径的耗时比值 {@code R = BYTECODE / METHODHANDLE} 共同构成降级阈值校准依据，
 * 判定标准见 {@code docs/core/性能基准/MethodInvokerDegradeScoreJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Thread)
public class MethodInvokerDegradeScoreBenchmark {

    /**
     * 全局自增序号：拼入动态类名，避免同一 JVM 内 INJECTION 重复注入同类名。
     */
    private static final AtomicInteger CLASS_SEQ = new AtomicInteger();

    /**
     * 规模点，格式为 {@code NxK}。取值来自用例文档 PF-004 的规模矩阵，
     * 已按 PF-004-04 剔除估算体积超过 JVM 单方法 64KB 上限的组合；
     * 同时剔除 K &gt; 10 的组合（回退路径当前实现不支持，见类注释）。
     */
    @Param({
            "1x0", "1x1", "1x5", "1x10",
            "10x0", "10x1", "10x5", "10x10",
            "50x0", "50x1", "50x5", "50x10",
            "100x0", "100x1", "100x5", "100x10",
            "200x0", "200x1", "200x5", "200x10",
            "400x0", "400x1", "400x5", "400x10"
    })
    public String scale;

    /** 当前规模点的方法数量。 */
    private int methodCount;

    /** 当前规模点每个方法的参数数量。 */
    private int paramCount;

    /** 当前规模点的体积预算评分，供报告交叉对照。 */
    private double budgetScore;

    /** 字节码路径访问器。 */
    private MethodByteCodeInvoker byteCodeInvoker;

    /** MethodHandle 回退路径访问器。 */
    private MethodHandleInvoker handleInvoker;

    /** 两条路径共用的实体实例。 */
    private Object entity;

    /** 两条路径共用的参数数组，避免基准方法内构造临时对象。 */
    private Object[] arguments;

    /** 取末端索引以覆盖 tableswitch 的最宽分派分支。 */
    private int targetIndex;

    /**
     * 按规模点生成动态类并初始化两条访问路径；所有准备工作发生在 {@code Level.Trial}，
     * 基准方法内只做调用与 Blackhole 消费。
     *
     * @throws IllegalStateException 动态类生成或实例化失败，或字节码路径意外降级时抛出
     */
    @Setup(Level.Trial)
    public void setup() {
        final String[] parts = scale.split("x");
        methodCount = Integer.parseInt(parts[0]);
        paramCount = Integer.parseInt(parts[1]);
        budgetScore = ByteCodeBudgetScore.methodByteCodeBudgetScore(methodCount, methodCount * paramCount);

        final Class<?> entityClass = generateMethodClass(methodCount, paramCount);
        byteCodeInvoker = MethodByteCodeInvoker.of(entityClass);
        // PF-004 只测量可生成的规模点；估算体积上限内若仍降级，说明算法常量已失准，必须显式暴露
        if (byteCodeInvoker == null) {
            throw new IllegalStateException("ByteCode invoker degraded unexpectedly at scale " + scale
                    + ", score=" + budgetScore);
        }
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
     *
     * @param blackhole 消费调用返回值，避免 JIT 消除分派调用
     */
    @Benchmark
    public void byteCode(Blackhole blackhole) {
        blackhole.consume(byteCodeInvoker.invoke(targetIndex, entity, arguments));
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
