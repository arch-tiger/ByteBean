package io.github.archtiger.bytebean.benchmarks.core.accessor;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.Holder;
import io.github.archtiger.bytebean.core.internal.support.model.MethodAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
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

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 聚合层索引查询基准（JMH 用例 PF-010，受控对照）。
 * <p>
 * 只度量「名称 / 签名 / 反射对象 → 索引」的查询成本，不做任何成员访问。
 * 被测路径是聚合层的哈希命中查询；对照路径是基准内的等价仿真——遍历全部候选方法、
 * 每次比较前取 {@code getParameterTypes()}（内部克隆）再逐元素比对，代表去线性扫描与去克隆之前的形态。
 * <p>
 * 查询结果必须被消费，否则 JMH 的 DCE 会删掉整个调用。仿真代码以 {@code emulated} 命名，
 * 不属于生产路径；口径与局限见 {@code docs/core/性能基准/AccessorIndexLookupJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class AccessorIndexLookupBenchmark {

    /** 取靠后的字段 / 方法，避免线性扫描在首个候选即命中而低估成本。 */
    private static final String FIELD_NAME = "field95";
    private static final String GETTER_NAME = "getField95";
    /** 零参签名常量：两条路径都不在基准方法内分配参数数组，隔离出「查询算法」这一个变量。 */
    private static final Class<?>[] NO_PARAM_TYPES = new Class<?>[0];

    private FieldAccessors fields;
    private MethodAccessors methods;
    private Method getterMethod;
    /** 仿真扫描的候选集，与 {@link ByteBeanMemberResolver#resolveMethods} 同源、同声明序。 */
    private Method[] candidates;

    /**
     * 预热两个聚合访问器，并准备反射对象与仿真候选集，基准方法内不做准备工作。
     */
    @Setup(Level.Trial)
    public void setup() {
        final Holder<FieldAccessors> fieldHolder = FieldAccessors.of(Field100Entity.class);
        if (fieldHolder.isEmpty()) {
            throw new IllegalStateException("FieldAccessors creation failed for Field100Entity");
        }
        fields = fieldHolder.value();

        final Holder<MethodAccessors> methodHolder = MethodAccessors.of(Field100Entity.class);
        if (methodHolder.isEmpty()) {
            throw new IllegalStateException("MethodAccessors creation failed for Field100Entity");
        }
        methods = methodHolder.value();

        try {
            getterMethod = Field100Entity.class.getMethod(GETTER_NAME);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("Cannot resolve getter: " + GETTER_NAME, e);
        }

        final List<MethodAccessMeta> resolved = ByteBeanMemberResolver.resolveMethods(Field100Entity.class);
        candidates = new Method[resolved.size()];
        for (int i = 0; i < resolved.size(); i++) {
            candidates[i] = resolved.get(i).method();
        }
    }

    /** PF-010-01：方法按名 + 参数类型查询，哈希命中后只在同名重载内比较。 */
    @Benchmark
    public int methodIndexOfNameAndParams() {
        return methods.indexOfNameAndParams(GETTER_NAME);
    }

    /** PF-010-02：等价仿真「线性扫描 + 每候选取参数类型」，代表改造前形态。 */
    @Benchmark
    public int emulatedScanWithClone() {
        final Method[] localCandidates = candidates;
        for (int i = 0; i < localCandidates.length; i++) {
            final Method candidate = localCandidates[i];
            if (GETTER_NAME.equals(candidate.getName())
                    && Arrays.equals(candidate.getParameterTypes(), NO_PARAM_TYPES)) {
                return i;
            }
        }
        return -1;
    }

    /** PF-010-03：按反射对象查询，HashMap 命中的 O(1) 参照。 */
    @Benchmark
    public int methodIndexOfMethod() {
        return methods.indexOfMethod(getterMethod);
    }

    /** PF-010-04：字段按名查询的现状量级参照。 */
    @Benchmark
    public int fieldIndexOfName() {
        return fields.getterIndexOfName(FIELD_NAME);
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{AccessorIndexLookupBenchmark.class.getName()});
    }
}
