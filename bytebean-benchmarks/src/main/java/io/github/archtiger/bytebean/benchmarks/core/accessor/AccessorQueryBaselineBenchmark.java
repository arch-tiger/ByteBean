package io.github.archtiger.bytebean.benchmarks.core.accessor;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.support.model.Holder;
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

import java.util.concurrent.TimeUnit;

/**
 * 索引查询跨版本对照基准（JMH 用例 PF-010 基线变体）。
 * <p>
 * 只使用改造前就存在的 API（{@code MethodAccessors.of} / {@code indexOfNameAndParams} /
 * {@code FieldAccessors.of} / {@code getterIndexOfName}），因此同一份源码可分别在改造前基线与当前实现上编译运行，
 * 得到真实的跨版本对照；查询目标与 {@code AccessorIndexLookupBenchmark} 相同，均为靠后成员。
 * <p>
 * 口径见 {@code docs/core/性能基准/AccessorIndexLookupJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class AccessorQueryBaselineBenchmark {

    private static final String FIELD_NAME = "field95";
    private static final String GETTER_NAME = "getField95";

    private FieldAccessors fields;
    private MethodAccessors methods;

    /**
     * 预热两个聚合访问器，保证查询在构造完成后测量。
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
    }

    /** PF-010-05：方法按名 + 参数类型查询。 */
    @Benchmark
    public int methodIndexOfNameAndParams() {
        return methods.indexOfNameAndParams(GETTER_NAME);
    }

    /** PF-010-06：字段按名查询。 */
    @Benchmark
    public int fieldGetterIndexOfName() {
        return fields.getterIndexOfName(FIELD_NAME);
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{AccessorQueryBaselineBenchmark.class.getName()});
    }
}
