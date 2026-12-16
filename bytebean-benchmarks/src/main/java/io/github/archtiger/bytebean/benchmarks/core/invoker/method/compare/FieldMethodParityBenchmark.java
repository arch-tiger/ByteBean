package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.FieldMethodParityEntity;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.bytecode.method.MethodByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.internal.invoker.method.MethodHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import io.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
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

import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 同一实体上字段访问器与方法访问器的 get / set 对照基准（JMH 用例 PF-014）。
 * <p>
 * 覆盖 Object 与基本类型返回、0 参与 1 参方法，并单列「固定 1 参入口」与「1 参变长入口」，
 * 用于判断方法路径的差距来自聚合层分发、入口形态还是装箱，而不是凭直觉优化。
 * 用例定义见 {@code docs/core/性能基准/FieldMethodParityJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 1, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldMethodParityBenchmark {

    private static final int INT_WRITE_VALUE = 7;
    private static final Object REF_WRITE_VALUE = "value";

    private FieldMethodParityEntity entity;
    private FieldAccessors fields;
    private MethodAccessors methods;
    private MethodHandleInvoker handleInvoker;
    private RawMethodInvoker rawInvoker;

    private int intFieldGetterIndex;
    private int intFieldSetterIndex;
    private int refFieldGetterIndex;
    private int refFieldSetterIndex;
    private int intMethodGetterIndex;
    private int intMethodSetterIndex;
    private int refMethodGetterIndex;
    private int refMethodSetterIndex;
    private int handleGetterIndex;
    private int handleSetterIndex;
    private int rawGetterIndex;

    /**
     * 解析字段索引、方法统一索引与句柄路径局部索引。
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        entity = new FieldMethodParityEntity();
        entity.intValue = INT_WRITE_VALUE;
        entity.refValue = REF_WRITE_VALUE;

        fields = Objects.requireNonNull(FieldAccessors.of(FieldMethodParityEntity.class).value());
        intFieldGetterIndex = fields.getterIndexOfName("intValue");
        intFieldSetterIndex = fields.setterIndexOfName("intValue");
        refFieldGetterIndex = fields.getterIndexOfName("refValue");
        refFieldSetterIndex = fields.setterIndexOfName("refValue");

        methods = Objects.requireNonNull(MethodAccessors.of(FieldMethodParityEntity.class).value());
        intMethodGetterIndex = methods.indexOfNameAndParams("getIntValue");
        intMethodSetterIndex = methods.indexOfNameAndParams("setIntValue", int.class);
        refMethodGetterIndex = methods.indexOfNameAndParams("getRefValue");
        refMethodSetterIndex = methods.indexOfNameAndParams("setRefValue", Object.class);

        final MethodGroup group = MethodGroup.localOf(FieldMethodParityEntity.class);
        handleGetterIndex = localIndexOf(group, "getRefValue", 0);
        handleSetterIndex = localIndexOf(group, "setRefValue", 1);
        handleInvoker = MethodHandleInvoker.of(FieldMethodParityEntity.class);

        final MethodGroup declaredGroup = MethodGroup.of(FieldMethodParityEntity.class)
                .filterDeclared(FieldMethodParityEntity.class);
        rawGetterIndex = indexOfMethod(declaredGroup.method0List(), "getRefValue");
        final ByteCodeGenerateResult<Class<? extends RawMethodInvoker>> generated =
                MethodByteCodeInvokerGenerator.generateClass(FieldMethodParityEntity.class);
        if (!generated.ok()) {
            throw new IllegalStateException("Cannot generate raw MethodInvoker for FieldMethodParityEntity");
        }
        rawInvoker = generated.invokerClass().getDeclaredConstructor().newInstance();

        if (intFieldGetterIndex < 0 || intFieldSetterIndex < 0 || refFieldGetterIndex < 0 || refFieldSetterIndex < 0
                || intMethodGetterIndex < 0 || intMethodSetterIndex < 0
                || refMethodGetterIndex < 0 || refMethodSetterIndex < 0
                || handleGetterIndex < 0 || handleSetterIndex < 0
                || rawGetterIndex < 0) {
            throw new IllegalStateException("Cannot resolve accessor index for FieldMethodParityEntity");
        }
    }

    /**
     * 在方法条目列表中按方法名查下标，下标即生成类 tableswitch 的局部入口序号。
     *
     * @param list       方法条目列表
     * @param methodName 方法名
     * @return 列表下标；未找到返回 -1
     */
    private static int indexOfMethod(List<MethodIdentify> list, String methodName) {
        for (int i = 0; i < list.size(); i++) {
            if (methodName.equals(list.get(i).access().method().getName())) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 在方法本地视图的完整列表中按名称与参数个数查下标，下标即句柄路径的局部索引。
     *
     * @param group     方法本地视图
     * @param name      方法名
     * @param paramSize 参数个数
     * @return 局部索引；未找到返回 -1
     */
    private static int localIndexOf(MethodGroup group, String name, int paramSize) {
        for (int i = 0; i < group.methodAllList().size(); i++) {
            final MethodIdentify identify = group.methodAllList().get(i);
            if (name.equals(identify.access().method().getName())
                    && identify.access().method().getParameterCount() == paramSize) {
                return i;
            }
        }
        return -1;
    }

    /** PF-014-01：直接读 int 字段，理论下界。 */
    @Benchmark
    public int directGetInt() {
        return entity.intValue;
    }

    /** PF-014-01：直接写 int 字段并回读，统一写路径的观测口径。 */
    @Benchmark
    public void directSetInt(Blackhole blackhole) {
        entity.intValue = INT_WRITE_VALUE;
        blackhole.consume(entity.intValue);
    }

    /** PF-014-02：FieldAccessors 读 int 字段。 */
    @Benchmark
    public int fieldGetInt() {
        return fields.getInt(intFieldGetterIndex, entity);
    }

    /** PF-014-02：FieldAccessors 写 int 字段。 */
    @Benchmark
    public void fieldSetInt(Blackhole blackhole) {
        fields.setInt(intFieldSetterIndex, entity, INT_WRITE_VALUE);
        blackhole.consume(entity.intValue);
    }

    /** PF-014-03：MethodAccessors 经零参定长入口读 int getter（无参数数组分配）。 */
    @Benchmark
    public int methodGetInt() {
        return methods.intInvoke(intMethodGetterIndex, entity);
    }

    /** PF-014-04：MethodAccessors 经定长 1 参入口写 int setter（基本类型入参，无装箱）。 */
    @Benchmark
    public void methodSetIntTyped(Blackhole blackhole) {
        methods.invokeInt1(intMethodSetterIndex, entity, INT_WRITE_VALUE);
        blackhole.consume(entity.intValue);
    }

    /** PF-014-05：MethodAccessors 经 Object 定长 1 参入口写 int setter（含装箱）。 */
    @Benchmark
    public void methodSetIntBoxed(Blackhole blackhole) {
        methods.invoke1(intMethodSetterIndex, entity, INT_WRITE_VALUE);
        blackhole.consume(entity.intValue);
    }

    /** PF-014-06：MethodAccessors 经 1 参变长入口写 int setter（每次调用分配 Object[1] 并装箱）。 */
    @Benchmark
    public void methodSetIntVarargs(Blackhole blackhole) {
        methods.invoke(intMethodSetterIndex, entity, INT_WRITE_VALUE);
        blackhole.consume(entity.intValue);
    }

    /** PF-014-01：直接读引用字段，理论下界。 */
    @Benchmark
    public Object directGetRef() {
        return entity.refValue;
    }

    /** PF-014-01：直接写引用字段并回读。 */
    @Benchmark
    public void directSetRef(Blackhole blackhole) {
        entity.refValue = REF_WRITE_VALUE;
        blackhole.consume(entity.refValue);
    }

    /** PF-014-02：FieldAccessors 读引用字段。 */
    @Benchmark
    public Object fieldGetRef() {
        return fields.get(refFieldGetterIndex, entity);
    }

    /** PF-014-02：FieldAccessors 写引用字段。 */
    @Benchmark
    public void fieldSetRef(Blackhole blackhole) {
        fields.set(refFieldSetterIndex, entity, REF_WRITE_VALUE);
        blackhole.consume(entity.refValue);
    }

    /** PF-014-03：MethodAccessors 经零参定长入口读 Object getter（无参数数组分配）。 */
    @Benchmark
    public Object methodGetRef() {
        return methods.invoke(refMethodGetterIndex, entity);
    }

    /** PF-014-04：MethodAccessors 经定长 1 参入口写 Object setter（无参数数组分配）。 */
    @Benchmark
    public void methodSetRef(Blackhole blackhole) {
        methods.invoke1(refMethodSetterIndex, entity, REF_WRITE_VALUE);
        blackhole.consume(entity.refValue);
    }

    /** PF-014-06：MethodAccessors 经 1 参变长入口写 Object setter（每次调用分配 Object[1]）。 */
    @Benchmark
    public void methodSetRefVarargs(Blackhole blackhole) {
        methods.invoke(refMethodSetterIndex, entity, REF_WRITE_VALUE);
        blackhole.consume(entity.refValue);
    }

    /** PF-014-08：MethodAccessors 经 Object 返回入口读 int getter（每次调用装箱）。 */
    @Benchmark
    public Object methodGetIntBoxed() {
        return methods.invoke(intMethodGetterIndex, entity);
    }

    /** PF-014-07：MethodHandle 回退路径读 Object getter。 */
    @Benchmark
    public Object handleGetRef() {
        return handleInvoker.invoke(handleGetterIndex, entity);
    }

    /** PF-014-07：MethodHandle 回退路径写 Object setter。 */
    @Benchmark
    public void handleSetRef(Blackhole blackhole) throws Throwable {
        handleInvoker.invoke1(handleSetterIndex, entity, REF_WRITE_VALUE);
        blackhole.consume(entity.refValue);
    }

    /** PF-014-09：裸生成类读 Object getter，隔离聚合层路由开销。 */
    @Benchmark
    public Object rawGetRef() {
        return rawInvoker.invoke(rawGetterIndex, entity);
    }

    /**
     * 独立运行本基准。
     *
     * @param args JMH 参数
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldMethodParityBenchmark.class.getName()});
    }
}
