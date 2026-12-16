package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.LayerCostAltEntity;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.LayerCostEntity;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.LayerCostSingleEntity;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.bytecode.method.MethodByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.internal.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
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
 * get / set 分层开销拆解基准（JMH 用例 PF-016）。
 * <p>
 * 由外向内逐层取下界：直接字段访问（理论下界）→ 裸生成访问器（基础 invoker 直调）
 * → 聚合 {@code *Accessors}（索引转换与路由）→ 单字段实体（无 tableswitch）
 * → 多态调用点（两个生成实现）。方法域同构对照：直接调用 → 裸生成 invoker → 聚合层。
 * 用例定义见 {@code docs/core/性能基准/LayerCostDecompositionJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class LayerCostDecompositionBenchmark {

    private static final int WRITE_VALUE = 7;
    private static final int INITIAL_VALUE = 5;
    private static final Object REF_VALUE = "value";

    private LayerCostEntity entity;
    private LayerCostAltEntity altEntity;
    private LayerCostSingleEntity singleEntity;

    private FieldAccessors fields;
    private RawFieldInvoker fieldInvoker;
    private int valueIndex;
    private int refIndex;

    private FieldAccessors singleFields;
    private int singleValueIndex;

    private FieldAccessors altFields;
    private int altValueIndex;

    private MethodAccessors methods;
    private RawMethodInvoker rawMethodInvoker;
    private int methodGetterIndex;
    private int methodSetterIndex;
    private int rawMethodGetterIndex;
    private int rawMethodSetterIndex;

    private int cursor;

    /**
     * 构建三类实体、字段/方法访问器与裸生成 invoker，并校验局部索引可用。
     *
     * @throws ReflectiveOperationException 生成类实例化失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        entity = new LayerCostEntity();
        entity.value = INITIAL_VALUE;
        entity.ref = REF_VALUE;
        altEntity = new LayerCostAltEntity();
        altEntity.value = INITIAL_VALUE;
        singleEntity = new LayerCostSingleEntity();
        singleEntity.value = INITIAL_VALUE;

        fields = Objects.requireNonNull(FieldAccessors.of(LayerCostEntity.class).value());
        valueIndex = fields.getterIndexOfName("value");
        refIndex = fields.getterIndexOfName("ref");
        fieldInvoker = Objects.requireNonNull(FieldByteCodeInvoker.of(LayerCostEntity.class));

        singleFields = Objects.requireNonNull(FieldAccessors.of(LayerCostSingleEntity.class).value());
        singleValueIndex = singleFields.getterIndexOfName("value");

        altFields = Objects.requireNonNull(FieldAccessors.of(LayerCostAltEntity.class).value());
        altValueIndex = altFields.getterIndexOfName("value");

        methods = Objects.requireNonNull(MethodAccessors.of(LayerCostEntity.class).value());
        methodGetterIndex = methods.indexOfNameAndParams("getValue");
        methodSetterIndex = methods.indexOfNameAndParams("setValue", int.class);

        final MethodGroup declared = MethodGroup.of(LayerCostEntity.class).filterDeclared(LayerCostEntity.class);
        rawMethodGetterIndex = localIndex(declared.method0List(), "getValue");
        rawMethodSetterIndex = localIndex(declared.method1List(), "setValue");
        final ByteCodeGenerateResult<Class<? extends RawMethodInvoker>> generated =
                MethodByteCodeInvokerGenerator.generateClass(LayerCostEntity.class);
        if (!generated.ok()) {
            throw new IllegalStateException("Cannot generate raw MethodInvoker for LayerCostEntity");
        }
        rawMethodInvoker = generated.invokerClass().getDeclaredConstructor().newInstance();

        validateFieldIndexes();
        validateMethodIndexes();
    }

    /**
     * 字段局部索引自检：单声明类目标下聚合索引与生成类局部索引一致。
     */
    private void validateFieldIndexes() {
        if (valueIndex < 0 || refIndex < 0 || singleValueIndex < 0 || altValueIndex < 0) {
            throw new IllegalStateException("Cannot resolve field index");
        }
        if (fieldInvoker.getInt(valueIndex, entity) != INITIAL_VALUE) {
            throw new IllegalStateException("Field local index mismatch on read");
        }
        fieldInvoker.setInt(valueIndex, entity, WRITE_VALUE);
        if (entity.value != WRITE_VALUE) {
            throw new IllegalStateException("Field local index mismatch on write");
        }
        entity.value = INITIAL_VALUE;
    }

    /**
     * 方法与裸生成 invoker 局部索引自检。
     */
    private void validateMethodIndexes() {
        if (methodGetterIndex < 0 || methodSetterIndex < 0
                || rawMethodGetterIndex < 0 || rawMethodSetterIndex < 0) {
            throw new IllegalStateException("Cannot resolve method index");
        }
        if (rawMethodInvoker.intInvoke(rawMethodGetterIndex, entity) != INITIAL_VALUE) {
            throw new IllegalStateException("Method local index mismatch on getter");
        }
        rawMethodInvoker.invokeInt1(rawMethodSetterIndex, entity, WRITE_VALUE);
        if (entity.value != WRITE_VALUE) {
            throw new IllegalStateException("Method local index mismatch on setter");
        }
        entity.value = INITIAL_VALUE;
    }

    /**
     * 在指定 arity 分组内按名称取生成类分派使用的索引：生成体 tableswitch 覆盖分组自身的索引区间，
     * 因此直接使用 {@link MethodIdentify#index()} 原值，不做偏移。
     *
     * @param list 分组列表
     * @param name 方法名
     * @return 分派索引；未找到返回 -1
     */
    private static int localIndex(List<MethodIdentify> list, String name) {
        for (MethodIdentify identify : list) {
            if (name.equals(identify.access().method().getName())) {
                return identify.index();
            }
        }
        return -1;
    }

    /** PF-016-01：直接读 int 字段，理论下界。 */
    @Benchmark
    public int directGetInt() {
        return entity.value;
    }

    /** PF-016-01：直接写 int 字段并回读。 */
    @Benchmark
    public void directSetInt(Blackhole blackhole) {
        entity.value = WRITE_VALUE;
        blackhole.consume(entity.value);
    }

    /** PF-016-02：裸生成字段访问器读 int（跳过聚合层）。 */
    @Benchmark
    public int invokerGetInt() {
        return fieldInvoker.getInt(valueIndex, entity);
    }

    /** PF-016-02：裸生成字段访问器写 int（跳过聚合层）。 */
    @Benchmark
    public void invokerSetInt(Blackhole blackhole) {
        fieldInvoker.setInt(valueIndex, entity, WRITE_VALUE);
        blackhole.consume(entity.value);
    }

    /** PF-016-03：聚合 FieldAccessors 读 int。 */
    @Benchmark
    public int accessorGetInt() {
        return fields.getInt(valueIndex, entity);
    }

    /** PF-016-03：聚合 FieldAccessors 写 int。 */
    @Benchmark
    public void accessorSetInt(Blackhole blackhole) {
        fields.setInt(valueIndex, entity, WRITE_VALUE);
        blackhole.consume(entity.value);
    }

    /** PF-016-04：单字段实体聚合层读 int（生成访问器无 tableswitch）。 */
    @Benchmark
    public int singleFieldGetInt() {
        return singleFields.getInt(singleValueIndex, singleEntity);
    }

    /** PF-016-04：单字段实体聚合层写 int（生成访问器无 tableswitch）。 */
    @Benchmark
    public void singleFieldSetInt(Blackhole blackhole) {
        singleFields.setInt(singleValueIndex, singleEntity, WRITE_VALUE);
        blackhole.consume(singleEntity.value);
    }

    /** PF-016-05：同一调用点交替两个实体的聚合读取（bimorphic 接口分派）。 */
    @Benchmark
    public int polymorphicGetInt() {
        cursor ^= 1;
        return cursor == 0
                ? fields.getInt(valueIndex, entity)
                : altFields.getInt(altValueIndex, altEntity);
    }

    /** PF-016-06：聚合 FieldAccessors 读引用字段。 */
    @Benchmark
    public Object accessorGetRef() {
        return fields.get(refIndex, entity);
    }

    /** PF-016-02：裸生成字段访问器读引用字段。 */
    @Benchmark
    public Object invokerGetRef() {
        return fieldInvoker.get(refIndex, entity);
    }

    /** PF-016-07：直接调用 getter（理论下界）。 */
    @Benchmark
    public int directCallGetInt() {
        return entity.getValue();
    }

    /** PF-016-07：直接调用 setter（理论下界）。 */
    @Benchmark
    public void directCallSetInt(Blackhole blackhole) {
        entity.setValue(WRITE_VALUE);
        blackhole.consume(entity.value);
    }

    /** PF-016-08：裸生成方法 invoker 经类型化零参入口读 int。 */
    @Benchmark
    public int invokerMethodGetInt() {
        return rawMethodInvoker.intInvoke(rawMethodGetterIndex, entity);
    }

    /** PF-016-08：裸生成方法 invoker 经类型化定长 1 参入口写 int。 */
    @Benchmark
    public void invokerMethodSetInt(Blackhole blackhole) {
        rawMethodInvoker.invokeInt1(rawMethodSetterIndex, entity, WRITE_VALUE);
        blackhole.consume(entity.value);
    }

    /** PF-016-09：聚合 MethodAccessors 经类型化零参入口读 int。 */
    @Benchmark
    public int accessorMethodGetInt() {
        return methods.intInvoke(methodGetterIndex, entity);
    }

    /** PF-016-09：聚合 MethodAccessors 经类型化定长 1 参入口写 int。 */
    @Benchmark
    public void accessorMethodSetInt(Blackhole blackhole) {
        methods.invokeInt1(methodSetterIndex, entity, WRITE_VALUE);
        blackhole.consume(entity.value);
    }

    /**
     * 独立运行本基准。
     *
     * @param args JMH 参数
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{LayerCostDecompositionBenchmark.class.getName()});
    }
}
