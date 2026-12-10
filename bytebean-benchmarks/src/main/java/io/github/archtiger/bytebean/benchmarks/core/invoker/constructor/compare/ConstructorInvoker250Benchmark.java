package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import cn.hutool.core.util.ReflectUtil;
import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Constructor250Entity;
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
 * 被测实体使用 benchmarks 自维护的手写夹具，直接调用路径由 Java 编译器静态绑定到构造器。
 * 参数数组、构造器对象、方法句柄与索引都在 {@code @Setup} 中准备一次，基准方法内不做准备工作。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@State(Scope.Benchmark)
public class ConstructorInvoker250Benchmark {

    /** 基准参数个数，与手写实体的构造器参数数量一致。 */
    private static final int PARAMETER_COUNT = 250;

    /** 250 个 int.class 组成的参数类型数组，用于反射 / MethodHandle / ByteBean 定位唯一构造器。 */
    private static final Class<?>[] PARAMETER_TYPES = new Class<?>[PARAMETER_COUNT];

    static {
        Arrays.fill(PARAMETER_TYPES, int.class);
    }

    /** 1..250 的装箱参数数组，在 Setup 中创建一次，所有路径共用同一份输入。 */
    private Object[] arguments;

    /** 手写实体的 Class，Hutool 路径按 Class 实例化时复用。 */
    private Class<?> entityClass;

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

        entityClass = Constructor250Entity.class;
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        sumHandle = entityLookup.findVarHandle(entityClass, "sum", int.class);

        reflectiveConstructor = entityClass.getConstructor(PARAMETER_TYPES);
        reflectiveConstructor.setAccessible(true);

        final MethodHandle constructorHandle = entityLookup.findConstructor(
                entityClass, MethodType.methodType(void.class, PARAMETER_TYPES));
        // 构造器原型的 250 个 int 先 asType 成 250 个 Object（由句柄负责拆箱），
        // 再 asSpreader 成单个 Object[] 入参，避免每次 invokeWithArguments 的动态解包开销；
        // 返回类型统一为 Object，使 invokeExact 调用点与实体具体类型解耦。
        final MethodType boxedParameterTypes = MethodType.methodType(
                Object.class, Collections.nCopies(PARAMETER_COUNT, Object.class));
        constructorSpreader = constructorHandle.asType(boxedParameterTypes)
                .asSpreader(Object[].class, PARAMETER_COUNT);

        byteBeanAccessors = Objects.requireNonNull(ConstructorAccessors.of(entityClass)).value();
        byteBeanConstructorIndex = byteBeanAccessors.getConstructorIndexByParamTypes(PARAMETER_TYPES);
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
        final Object instance = new Constructor250Entity(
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
                (int) arguments[95], (int) arguments[96], (int) arguments[97], (int) arguments[98], (int) arguments[99],
                (int) arguments[100], (int) arguments[101], (int) arguments[102], (int) arguments[103], (int) arguments[104],
                (int) arguments[105], (int) arguments[106], (int) arguments[107], (int) arguments[108], (int) arguments[109],
                (int) arguments[110], (int) arguments[111], (int) arguments[112], (int) arguments[113], (int) arguments[114],
                (int) arguments[115], (int) arguments[116], (int) arguments[117], (int) arguments[118], (int) arguments[119],
                (int) arguments[120], (int) arguments[121], (int) arguments[122], (int) arguments[123], (int) arguments[124],
                (int) arguments[125], (int) arguments[126], (int) arguments[127], (int) arguments[128], (int) arguments[129],
                (int) arguments[130], (int) arguments[131], (int) arguments[132], (int) arguments[133], (int) arguments[134],
                (int) arguments[135], (int) arguments[136], (int) arguments[137], (int) arguments[138], (int) arguments[139],
                (int) arguments[140], (int) arguments[141], (int) arguments[142], (int) arguments[143], (int) arguments[144],
                (int) arguments[145], (int) arguments[146], (int) arguments[147], (int) arguments[148], (int) arguments[149],
                (int) arguments[150], (int) arguments[151], (int) arguments[152], (int) arguments[153], (int) arguments[154],
                (int) arguments[155], (int) arguments[156], (int) arguments[157], (int) arguments[158], (int) arguments[159],
                (int) arguments[160], (int) arguments[161], (int) arguments[162], (int) arguments[163], (int) arguments[164],
                (int) arguments[165], (int) arguments[166], (int) arguments[167], (int) arguments[168], (int) arguments[169],
                (int) arguments[170], (int) arguments[171], (int) arguments[172], (int) arguments[173], (int) arguments[174],
                (int) arguments[175], (int) arguments[176], (int) arguments[177], (int) arguments[178], (int) arguments[179],
                (int) arguments[180], (int) arguments[181], (int) arguments[182], (int) arguments[183], (int) arguments[184],
                (int) arguments[185], (int) arguments[186], (int) arguments[187], (int) arguments[188], (int) arguments[189],
                (int) arguments[190], (int) arguments[191], (int) arguments[192], (int) arguments[193], (int) arguments[194],
                (int) arguments[195], (int) arguments[196], (int) arguments[197], (int) arguments[198], (int) arguments[199],
                (int) arguments[200], (int) arguments[201], (int) arguments[202], (int) arguments[203], (int) arguments[204],
                (int) arguments[205], (int) arguments[206], (int) arguments[207], (int) arguments[208], (int) arguments[209],
                (int) arguments[210], (int) arguments[211], (int) arguments[212], (int) arguments[213], (int) arguments[214],
                (int) arguments[215], (int) arguments[216], (int) arguments[217], (int) arguments[218], (int) arguments[219],
                (int) arguments[220], (int) arguments[221], (int) arguments[222], (int) arguments[223], (int) arguments[224],
                (int) arguments[225], (int) arguments[226], (int) arguments[227], (int) arguments[228], (int) arguments[229],
                (int) arguments[230], (int) arguments[231], (int) arguments[232], (int) arguments[233], (int) arguments[234],
                (int) arguments[235], (int) arguments[236], (int) arguments[237], (int) arguments[238], (int) arguments[239],
                (int) arguments[240], (int) arguments[241], (int) arguments[242], (int) arguments[243], (int) arguments[244],
                (int) arguments[245], (int) arguments[246], (int) arguments[247], (int) arguments[248], (int) arguments[249]);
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
