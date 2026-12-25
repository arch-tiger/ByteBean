package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import com.esotericsoftware.reflectasm.ConstructorAccess;
import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Constructor100Entity;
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
import java.util.concurrent.TimeUnit;

/**
 * 100 参数构造器实例化性能对比（JMH 用例 PF-003）。
 * <p>
 * 四类方式横向对比：直接调用、传统反射、MethodHandle、ByteBean Accessor。
 * 本基准只测量「创建对象」的开销，不纳入字段读写方式
 * <p>
 * <b>公平性约定</b>：
 * <ol>
 *   <li>所有路径共用同一个 {@code Object[] arguments} 作为输入：100 个装箱 Integer，
 *       直接调用路径也逐项强转拆箱，保证「一次只变一个变量」——变的只有调用机制本身；</li>
 *   <li>所有路径都消费实例的 {@code sum} 字段而非仅消费引用，
 *       强制 JIT 完成对象构造与字段计算，避免标量替换把直接调用优化成近乎零成本；</li>
 *   <li>MethodHandle 使用预先生成的 {@code asSpreader} + {@code invokeExact}，
 *       不用 {@code invokeWithArguments} 这种带数组解包开销的最慢调用形式。</li>
 * </ol>
 * 被测实体使用 benchmarks 自维护的手写夹具，直接调用路径由 Java 编译器静态绑定到构造器。
 * 参数数组、构造器对象、方法句柄与索引都在 {@code @Setup} 中准备一次，基准方法内不做准备工作。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class ConstructorInvoker100Benchmark {

    /** 基准参数个数，与手写实体的构造器参数数量一致。 */
    private static final int PARAMETER_COUNT = 100;

    /** 100 个 int.class 组成的参数类型数组，用于反射 / MethodHandle / ByteBean 定位唯一构造器。 */
    private static final Class<?>[] PARAMETER_TYPES = new Class<?>[PARAMETER_COUNT];

    static {
        Arrays.fill(PARAMETER_TYPES, int.class);
    }

    /** 1..100 的装箱参数数组，在 Setup 中创建一次，所有路径共用同一份输入。 */
    private Object[] arguments;

    /** 手写实体的 Class。 */
    private Class<?> entityClass;

    /** 所有路径共用的 sum 字段句柄，保证实例状态消费口径一致。 */
    private VarHandle sumHandle;

    /** 传统反射构造器对象。 */
    private Constructor<?> reflectiveConstructor;

    /** 预生成的 spreader：把 Object[] 摊开成 100 个参数，配合 invokeExact 使用。 */
    private MethodHandle constructorSpreader;

    /** ByteBean 聚合构造器访问器。 */
    private ConstructorAccessors byteBeanAccessors;

    /** 100 参数构造器在 ByteBean 索引空间中的位置。 */
    private int byteBeanConstructorIndex;

    /** ReflectASM 构造器访问器。 */
    private ConstructorAccess reflectasmConstructorAccess;

    /** ByteBean 基础 invoker 直调。 */
    private ConstructorInvoker rawConstructorInvoker;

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

        entityClass = Constructor100Entity.class;
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        sumHandle = entityLookup.findVarHandle(entityClass, "sum", int.class);

        reflectiveConstructor = entityClass.getConstructor(PARAMETER_TYPES);
        reflectiveConstructor.setAccessible(true);

        final MethodHandle constructorHandle = entityLookup.findConstructor(
                entityClass, MethodType.methodType(void.class, PARAMETER_TYPES));
        // 构造器原型的 100 个 int 先 asType 成 100 个 Object（由句柄负责拆箱），
        // 再 asSpreader 成单个 Object[] 入参，避免每次 invokeWithArguments 的动态解包开销；
        // 返回类型统一为 Object，使 invokeExact 调用点与实体具体类型解耦。
        final MethodType boxedParameterTypes = MethodType.methodType(
                Object.class, Collections.nCopies(PARAMETER_COUNT, Object.class));
        constructorSpreader = constructorHandle.asType(boxedParameterTypes)
                .asSpreader(Object[].class, PARAMETER_COUNT);

        byteBeanAccessors = ConstructorAccessors.of(entityClass).orElseThrow();
        // reflectasmConstructorAccess = ConstructorAccess.get(entityClass); // ReflectASM 仅支持无参构造
        rawConstructorInvoker = ConstructorByteCodeInvoker.of(entityClass).orElseThrow();
        byteBeanConstructorIndex = byteBeanAccessors.indexOfParams(PARAMETER_TYPES);
        // 查询入口只返回 -1；初始化阶段显式快速失败，避免基准使用无效索引
        if (byteBeanConstructorIndex < 0) {
            throw new IllegalStateException("Cannot find constructor with parameter types: "
                    + Arrays.toString(PARAMETER_TYPES));
        }
    }

    /**
     * 直接调用：逐项拆箱后调用手写实体构造器，与其他路径共用同一个 Object[]。
     *
     * @param blackhole 消费实例字段，阻止 JIT 消除对象构造
     */
    @Benchmark
    public void direct(Blackhole blackhole) {
        final Object instance = new Constructor100Entity(
                (int) arguments[0], (int) arguments[1], (int) arguments[2], (int) arguments[3], (int) arguments[4],
                (int) arguments[5], (int) arguments[6], (int) arguments[7], (int) arguments[8], (int) arguments[9],
                (int) arguments[10], (int) arguments[11], (int) arguments[12], (int) arguments[13], (int) arguments[14],
                (int) arguments[15], (int) arguments[16], (int) arguments[17], (int) arguments[18], (int) arguments[19],
                (int) arguments[20], (int) arguments[21], (int) arguments[22], (int) arguments[23], (int) arguments[24],
                (int) arguments[25], (int) arguments[26], (int) arguments[27], (int) arguments[28], (int) arguments[29],
                (int) arguments[30], (int) arguments[31], (int) arguments[32], (int) arguments[33], (int) arguments[34],
                (int) arguments[35], (int) arguments[36], (int) arguments[37], (int) arguments[38], (int) arguments[39],
                (int) arguments[40], (int) arguments[41], (int) arguments[42], (int) arguments[43], (int) arguments[44],
                (int) arguments[45], (int) arguments[46], (int) arguments[47], (int) arguments[48], (int) arguments[49],
                (int) arguments[50], (int) arguments[51], (int) arguments[52], (int) arguments[53], (int) arguments[54],
                (int) arguments[55], (int) arguments[56], (int) arguments[57], (int) arguments[58], (int) arguments[59],
                (int) arguments[60], (int) arguments[61], (int) arguments[62], (int) arguments[63], (int) arguments[64],
                (int) arguments[65], (int) arguments[66], (int) arguments[67], (int) arguments[68], (int) arguments[69],
                (int) arguments[70], (int) arguments[71], (int) arguments[72], (int) arguments[73], (int) arguments[74],
                (int) arguments[75], (int) arguments[76], (int) arguments[77], (int) arguments[78], (int) arguments[79],
                (int) arguments[80], (int) arguments[81], (int) arguments[82], (int) arguments[83], (int) arguments[84],
                (int) arguments[85], (int) arguments[86], (int) arguments[87], (int) arguments[88], (int) arguments[89],
                (int) arguments[90], (int) arguments[91], (int) arguments[92], (int) arguments[93], (int) arguments[94],
                (int) arguments[95], (int) arguments[96], (int) arguments[97], (int) arguments[98], (int) arguments[99]);
        blackhole.consume((int) sumHandle.get(instance));
    }

    /**
     * 传统反射：使用预先解析并 setAccessible 的 Constructor 对象。
     *
     * @param blackhole 消费实例字段
     * @throws Exception 反射调用失败时抛出
     */
    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        blackhole.consume((int) sumHandle.get(reflectiveConstructor.newInstance(arguments)));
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
    // ReflectASM 仅支持无参构造器，args 场景跳过

    /** ByteBean 基础 invoker 直调（无聚合路由）。 */
    @Benchmark
    public void byteBeanRaw(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(rawConstructorInvoker.newInstance(
                byteBeanConstructorIndex, arguments)));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{ConstructorInvoker100Benchmark.class.getName()});
    }
}
