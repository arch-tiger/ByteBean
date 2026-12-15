package io.github.archtiger.bytebean.benchmarks.core.accessor;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Constructor10Entity;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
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
 * 访问器构建跨版本对照基准（JMH 用例 PF-011 基线变体）。
 * <p>
 * 只使用改造前就存在的 API，同一份源码可在改造前基线与当前实现上分别编译运行。改造前每次调用都重新解析与分组，
 * 改造后命中按类缓存，因此差值即缓存收益。
 * <p>
 * 口径见 {@code docs/core/性能基准/AccessorStartupJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class AccessorBuildBaselineBenchmark {

    /**
     * 预热三类访问器与分组，保证基准方法内不做首次构建。
     */
    @Setup(Level.Trial)
    public void setup() {
        if (MethodAccessors.of(Field100Entity.class).isEmpty()) {
            throw new IllegalStateException("MethodAccessors creation failed for Field100Entity");
        }
        if (FieldAccessors.of(Field100Entity.class).isEmpty()) {
            throw new IllegalStateException("FieldAccessors creation failed for Field100Entity");
        }
        if (ConstructorAccessors.of(Constructor10Entity.class).isEmpty()) {
            throw new IllegalStateException("ConstructorAccessors creation failed for Constructor10Entity");
        }
    }

    /** PF-011-05：方法访问器构建入口。 */
    @Benchmark
    public boolean methodAccessorsOf() {
        return MethodAccessors.of(Field100Entity.class).nonEmpty();
    }

    /** PF-011-06：字段访问器构建入口。 */
    @Benchmark
    public boolean fieldAccessorsOf() {
        return FieldAccessors.of(Field100Entity.class).nonEmpty();
    }

    /** PF-011-07：构造器访问器构建入口。 */
    @Benchmark
    public boolean constructorAccessorsOf() {
        return ConstructorAccessors.of(Constructor10Entity.class).nonEmpty();
    }

    /** PF-011-08：方法分组入口。 */
    @Benchmark
    public boolean methodGroupOf() {
        return MethodGroup.of(Field100Entity.class).ok();
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{AccessorBuildBaselineBenchmark.class.getName()});
    }
}
