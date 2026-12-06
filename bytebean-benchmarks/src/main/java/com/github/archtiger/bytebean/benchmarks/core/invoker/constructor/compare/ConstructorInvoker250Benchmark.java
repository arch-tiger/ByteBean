package com.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import cn.hutool.core.util.ReflectUtil;
import com.github.archtiger.bytebean.core.ConstructorAccessors;
import com.github.archtiger.bytebean.benchmarks.core.fixtures.BenchmarkEntityFactory;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.Collections;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 250 参数构造器实例化性能对比（JMH 用例 PF-003 的同构补充）。
 * <p>
 * 五类方式横向对比：直接调用、传统反射、Hutool ReflectUtil、MethodHandle、ByteBean Accessor。
 * 测量口径与其他规模点一致，参数规模取统一区间 10 / 100 / 200 / 250 的 250，逼近 JVM 254 参数槽上限（见 docs/测试规范.md 4.2.1）。
 * 现有用例文档仅覆盖 100 参数场景（PF-003），本基准不另立用例编号。
 * <p>
 * <b>规模约束</b>：250 个 int 参数加 this 共 251 个参数槽，低于 JVM 实例方法 255 槽上限；
 * 按现有体积预算模型评分约 0.044，远低于 0.13 降级阈值，因此 ByteBean 项仍走字节码路径，
 * 不会与 MethodHandle 项退化为同一实现。参数下标超过 127 后取参指令由 BIPUSH 切换为 SIPUSH，
 * 该成本已由评分模型的每参数上界覆盖，不改变基准的横向可比性。
 * <p>
 * <b>公平性约定</b>：
 * <ol>
 *   <li>所有路径共用同一个 {@code Object[] arguments} 作为输入：250 个装箱 Integer，
 *       直接调用路径也逐项强转拆箱，保证「一次只变一个变量」——变的只有调用机制本身；</li>
 *   <li>所有路径都消费实例的 {@code sum} 字段而非仅消费引用，
 *       强制 JIT 完成对象构造与字段计算，避免标量替换把直接调用优化成近乎零成本；</li>
 *   <li>MethodHandle 使用预先生成的 {@code asSpreader} + {@code invokeExact}，
 *       不用 {@code invokeWithArguments} 这种带数组解包开销的最慢调用形式。</li>
 * </ol>
 * 被测实体由 ByteBuddy 按参数个数动态生成，直接调用路径通过生成类内部的静态工厂进入构造器。
 * 参数数组、构造器对象、方法句柄与索引都在 {@code @Setup} 中准备一次，基准方法内不做准备工作。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@State(Scope.Benchmark)
public class ConstructorInvoker250Benchmark {

    /** 基准参数个数，与动态生成实体的构造器参数数量一致。 */
    private static final int PARAMETER_COUNT = 250;

    /** 250 个 int.class 组成的参数类型数组，用于反射 / MethodHandle / ByteBean 定位唯一构造器。 */
    private static final Class<?>[] PARAMETER_TYPES = new Class<?>[PARAMETER_COUNT];

    static {
        Arrays.fill(PARAMETER_TYPES, int.class);
    }

    /** 1..250 的装箱参数数组，在 Setup 中创建一次，所有路径共用同一份输入。 */
    private Object[] arguments;

    /** 动态生成的实体 Class，Hutool 路径按 Class 实例化时复用。 */
    private Class<?> entityClass;

    /** 绑定生成类静态工厂的直调句柄，供直接调用路径使用。 */
    private BenchmarkEntityFactory.DirectConstructor directConstructor;

    /** 所有路径共用的 sum 字段句柄，保证实例状态消费口径一致。 */
    private VarHandle sumHandle;

    /** 传统反射构造器对象。 */
    private Constructor<?> reflectiveConstructor;

    /** 预生成的 spreader：把 Object[] 摊开成 250 个参数，配合 invokeExact 使用。 */
    private MethodHandle constructorSpreader;

    /** ByteBean 聚合构造器访问器。 */
    private ConstructorAccessors byteBeanAccessors;

    /** 250 参数构造器在 ByteBean 索引空间中的位置。 */
    private int byteBeanConstructorIndex;

    /**
     * 一次性准备所有基准输入与访问句柄。
     *
     * @throws Throwable 构造器查找或句柄创建失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        arguments = new Object[PARAMETER_COUNT];
        for (int i = 0; i < PARAMETER_COUNT; i++) {
            arguments[i] = i + 1;
        }

        // 被测实体按参数个数动态生成；静态工厂内部以静态绑定方式调用构造器
        entityClass = BenchmarkEntityFactory.constructorEntityClass(PARAMETER_COUNT);
        directConstructor = BenchmarkEntityFactory.directConstructor(entityClass);
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        sumHandle = entityLookup.findVarHandle(entityClass, "sum", int.class);

        reflectiveConstructor = entityClass.getConstructor(PARAMETER_TYPES);
        reflectiveConstructor.setAccessible(true);

        final MethodHandle constructorHandle = entityLookup.findConstructor(
                entityClass, MethodType.methodType(void.class, PARAMETER_TYPES));
        // 构造器原型的 250 个 int 先 asType 成 250 个 Object（由句柄负责拆箱），
        // 再 asSpreader 成单个 Object[] 入参，避免每次 invokeWithArguments 的动态解包开销；
        // 返回类型统一为 Object，使 invokeExact 调用点与动态类的具体类型解耦。
        final MethodType boxedParameterTypes = MethodType.methodType(
                Object.class, Collections.nCopies(PARAMETER_COUNT, Object.class));
        constructorSpreader = constructorHandle.asType(boxedParameterTypes)
                .asSpreader(Object[].class, PARAMETER_COUNT);

        byteBeanAccessors = Objects.requireNonNull(ConstructorAccessors.of(entityClass)).value();
        byteBeanConstructorIndex = byteBeanAccessors.getConstructorIndex(PARAMETER_TYPES);
        // 查询入口只返回 -1；初始化阶段显式快速失败，避免基准使用无效索引
        if (byteBeanConstructorIndex < 0) {
            throw new IllegalStateException("Cannot find constructor with parameter types: "
                    + Arrays.toString(PARAMETER_TYPES));
        }
    }

    /**
     * 直接调用：通过生成类静态工厂进入真正的构造器调用，与其他路径共用同一个 Object[]。
     *
     * @param blackhole 消费实例字段，阻止 JIT 消除对象构造
     */
    @Benchmark
    public void direct(Blackhole blackhole) {
        // 直接调用路径进入生成类静态工厂，工厂内部逐项拆箱后调用构造器
        final Object instance = directConstructor.create(arguments);
        blackhole.consume((int) sumHandle.get(instance));
    }

    /**
     * 传统反射：使用预先解析并 setAccessible 的 Constructor 对象。
     *
     * @param blackhole 消费实例字段
     * @throws Exception 反射调用失败时抛出
     */
    @Benchmark
    public void reflection(Blackhole blackhole) throws Exception {
        blackhole.consume((int) sumHandle.get(reflectiveConstructor.newInstance(arguments)));
    }

    /**
     * Hutool ReflectUtil：高层反射 API，包含其内部的参数适配开销。
     *
     * @param blackhole 消费实例字段
     */
    @Benchmark
    public void hutool(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(ReflectUtil.newInstance(entityClass, arguments)));
    }

    /**
     * MethodHandle：预生成 spreader，用 invokeExact 精确调用，代表 MethodHandle 的正常用法。
     *
     * @param blackhole 消费实例字段
     * @throws Throwable 句柄调用失败时抛出
     */
    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        blackhole.consume((int) sumHandle.get(constructorSpreader.invokeExact(arguments)));
    }

    /**
     * ByteBean Accessor：按参数类型定位索引后委托给底层构造器调用器。
     *
     * @param blackhole 消费实例字段
     */
    @Benchmark
    public void byteBean(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(byteBeanAccessors.newInstance(
                byteBeanConstructorIndex, arguments)));
    }

    /** 以完整类名运行该基准，避免与其他基准互相干扰。 */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{ConstructorInvoker250Benchmark.class.getName()});
    }
}
