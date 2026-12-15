package io.github.archtiger.bytebean.benchmarks.extensions.copier;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field10Entity;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.extensions.copier.BeanCopier;
import io.github.archtiger.bytebean.extensions.copier.Converter;
import io.github.archtiger.bytebean.extensions.copier.ConverterRegistry;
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

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.concurrent.TimeUnit;

/**
 * 复制入口跨版本对照基准（JMH 用例 PF-014 基线变体）。
 * <p>
 * 只使用改造前就存在的公共入口 {@code BeanCopier.copyInto} 两个重载，因此同一份源码可在改造前基线与当前实现上
 * 分别编译运行：改造前带 registry 的入口每份对象重建计划，改造后与无 registry 入口共用按类型对缓存的计划。
 * 两条路径共用同一源 / 目标实例与同一批字段，写后统一用 {@code VarHandle} 回读。
 * <p>
 * 口径见 {@code docs/extensions/性能基准/BeanCopierPlanCacheJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class BeanCopierCopyBaselineBenchmark {

    /** 字段数 N，与 core 机制级基准共用规模点。 */
    @Param({"10", "100"})
    public int fieldCount;

    private Object source;
    private Object target;
    private VarHandle[] readBackHandles;
    private ConverterRegistry registry;

    /**
     * 一次性准备实例、回读句柄与非空 registry，并预热两个入口。
     *
     * @throws ReflectiveOperationException 实例化或字段解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        final Class<?> entityClass = fieldCount == 10 ? Field10Entity.class : Field100Entity.class;
        source = entityClass.getDeclaredConstructor().newInstance();
        target = entityClass.getDeclaredConstructor().newInstance();

        readBackHandles = new VarHandle[fieldCount];
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(
                entityClass, MethodHandles.lookup());
        for (int i = 0; i < fieldCount; i++) {
            final String fieldName = "field" + (i + 1);
            readBackHandles[i] = entityLookup.findVarHandle(entityClass, fieldName, Integer.class);
            readBackHandles[i].set(source, i + 1);
            readBackHandles[i].set(target, -1);
        }

        registry = new ConverterRegistry().register(
                Converter.of(String.class, Integer.class, Integer::parseInt));
        BeanCopier.copyInto(source, target);
        BeanCopier.copyInto(source, target, registry);
    }

    /**
     * 读回全部目标字段交给 Blackhole，保证两条路径承担相同的状态消费开销。
     *
     * @param blackhole 消费目标字段当前值
     */
    private void consumeTargetFields(Blackhole blackhole) {
        for (VarHandle handle : readBackHandles) {
            blackhole.consume(handle.get(target));
        }
    }

    /** PF-014-06：无 registry 就地复制入口。 */
    @Benchmark
    public void copyInto(Blackhole blackhole) {
        BeanCopier.copyInto(source, target);
        consumeTargetFields(blackhole);
    }

    /** PF-014-07：带非空 registry 的就地复制入口。 */
    @Benchmark
    public void copyIntoWithRegistry(Blackhole blackhole) {
        BeanCopier.copyInto(source, target, registry);
        consumeTargetFields(blackhole);
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{BeanCopierCopyBaselineBenchmark.class.getName()});
    }
}
