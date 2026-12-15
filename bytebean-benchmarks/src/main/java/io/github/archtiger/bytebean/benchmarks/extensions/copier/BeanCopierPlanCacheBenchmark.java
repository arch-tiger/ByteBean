package io.github.archtiger.bytebean.benchmarks.extensions.copier;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field10Entity;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.extensions.copier.BeanCopier;
import io.github.archtiger.bytebean.extensions.copier.Converter;
import io.github.archtiger.bytebean.extensions.copier.ConverterRegistry;
import io.github.archtiger.bytebean.extensions.copier.internal.model.CopyFunction;
import io.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;
import io.github.archtiger.bytebean.extensions.copier.internal.resolver.CopyResolver;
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
 * 复制计划缓存基准（JMH 用例 PF-014，受控对照）。
 * <p>
 * 四条路径共用同一源实例、同一目标实例与同一批字段，写入工作量完全相同：
 * {@code CACHED} / {@code CACHED_REGISTRY} 走生产入口 {@link BeanCopier#copyInto}，命中按类型对缓存的计划；
 * {@code FRESH_PLAN} / {@code FRESH_PLAN_REGISTRY} 在基准内直接经 {@link CopyResolver#resolve} 解析计划后再执行，
 * 等价仿真「每份对象重建计划」的形态。两者之差即计划解析这一项的成本。
 * <p>
 * registry 只含一个与夹具类型对无关的转换器条目，保证非空规范化不退化到严格匹配快路径，同时不触发任何转换调用。
 * 用例定义与局限见 {@code docs/extensions/性能基准/BeanCopierPlanCacheJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class BeanCopierPlanCacheBenchmark {

    /** 字段数 N，与 core 机制级基准共用规模点。 */
    @Param({"10", "100"})
    public int fieldCount;

    private Object source;
    private Object target;

    /** 目标字段的公共回读句柄，四条路径共用。 */
    private VarHandle[] readBackHandles;

    /** 计划缓存键，按类型对构造，与 {@code BeanCopier} 内部同源。 */
    private CopyKey key;

    private ConverterRegistry registry;

    /**
     * 一次性准备实例、回读句柄、缓存键与转换器注册表，并预热两条生产入口。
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

        key = new CopyKey(entityClass, entityClass);
        registry = new ConverterRegistry().register(
                Converter.of(String.class, Integer.class, Integer::parseInt));
        // 预热生产入口，使四条路径都在计划已缓存的稳定态下测量
        BeanCopier.copyInto(source, target);
        BeanCopier.copyInto(source, target, registry);
    }

    /**
     * 读回全部目标字段交给 Blackhole，保证四条路径承担相同的状态消费开销。
     *
     * @param blackhole 消费目标字段当前值
     */
    private void consumeTargetFields(Blackhole blackhole) {
        for (VarHandle handle : readBackHandles) {
            blackhole.consume(handle.get(target));
        }
    }

    /** PF-014-01：生产入口，命中按类型对缓存的计划。 */
    @Benchmark
    public void cached(Blackhole blackhole) {
        BeanCopier.copyInto(source, target);
        consumeTargetFields(blackhole);
    }

    /** PF-014-02：等价仿真每份对象重建计划。 */
    @Benchmark
    public void freshPlan(Blackhole blackhole) {
        final CopyFunction<Object, Object> plan = CopyResolver.resolve(key);
        plan.copy(source, target, null);
        consumeTargetFields(blackhole);
    }

    /** PF-014-03：生产入口 + 非空 registry，同样命中缓存计划。 */
    @Benchmark
    public void cachedWithRegistry(Blackhole blackhole) {
        BeanCopier.copyInto(source, target, registry);
        consumeTargetFields(blackhole);
    }

    /** PF-014-04：等价仿真每份对象重建计划 + 非空 registry。 */
    @Benchmark
    public void freshPlanWithRegistry(Blackhole blackhole) {
        final CopyFunction<Object, Object> plan = CopyResolver.resolve(key);
        plan.copy(source, target, registry);
        consumeTargetFields(blackhole);
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{BeanCopierPlanCacheBenchmark.class.getName()});
    }
}
