package io.github.archtiger.bytebean.benchmarks.core.accessor;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.ReflectUtil;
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

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * 访问器构造基准（JMH 用例 PF-011，受控对照）。
 * <p>
 * 对照三层命中成本：{@code MethodAccessors.of} → {@code MethodGroup.of} →
 * {@code ByteBeanMemberResolver.resolveMethods}；并用基准内的等价仿真给出「每次 {@code of()}
 * 重新装配分组」的代价量级——复制候选数组、过滤不可访问方法、按声明类排序。
 * <p>
 * 仿真不含分桶与索引装配，故只用于说明缓存省掉的解析量级，不得反推为改造前 {@code of()} 的端到端耗时。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class AccessorStartupBenchmark {

    private static final Class<?> TARGET = Field100Entity.class;

    /** 仿真装配的排序口径：按名称与参数个数，仅用于给出与真实装配同量级的代价。 */
    private static final Comparator<Method> ASSEMBLY_ORDER =
            Comparator.comparing(Method::getName).thenComparingInt(Method::getParameterCount);

    /**
     * 预热三层缓存，保证全部基准方法都在命中态下测量。
     */
    @Setup(Level.Trial)
    public void setup() {
        final Optional<MethodAccessors> holder = MethodAccessors.of(TARGET);
        if (holder.isEmpty()) {
            throw new IllegalStateException("MethodAccessors creation failed for " + TARGET.getName());
        }
        if (!MethodGroup.of(TARGET).ok()) {
            throw new IllegalStateException("MethodGroup creation failed for " + TARGET.getName());
        }
        if (ByteBeanMemberResolver.resolveMethods(TARGET).isEmpty()) {
            throw new IllegalStateException("resolveMethods returned empty list for " + TARGET.getName());
        }
    }

    /** PF-011-01：聚合层缓存命中，用户实际调用点。 */
    @Benchmark
    public void accessorsHit(Blackhole blackhole) {
        blackhole.consume(MethodAccessors.of(TARGET).isPresent());
    }

    /** PF-011-02：分组缓存命中，剥离聚合层后的命中成本。 */
    @Benchmark
    public void groupHit(Blackhole blackhole) {
        blackhole.consume(MethodGroup.of(TARGET).ok());
    }

    /** PF-011-03：解析结果缓存命中，最内层命中成本。 */
    @Benchmark
    public void resolveHit(Blackhole blackhole) {
        blackhole.consume(ByteBeanMemberResolver.resolveMethods(TARGET).size());
    }

    /** PF-011-04：等价仿真「重新装配分组」，代表无分组缓存时每次构造需付的代价。 */
    @Benchmark
    public void emulatedGroupRebuild(Blackhole blackhole) {
        final List<Method> resolvedView = ReflectUtil.getMethods(TARGET);
        final Method[] ordered = resolvedView.toArray(new Method[0]);
        Arrays.sort(ordered, ASSEMBLY_ORDER);
        int count = 0;
        for (Method method : ordered) {
            if (Modifier.isStatic(method.getModifiers()) || method.getDeclaringClass() == Object.class) {
                continue;
            }
            count++;
        }
        blackhole.consume(count);
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{AccessorStartupBenchmark.class.getName()});
    }
}
