package io.github.archtiger.bytebean.benchmarks.core.invoker.method.raw;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.TypedMethodEntity;
import io.github.archtiger.bytebean.core.internal.bytecode.method.MethodByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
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

import java.util.concurrent.TimeUnit;

/**
 * 零参定长入口调用形态基准（JMH 用例 PF-013，机制层受控对照）。
 * <p>
 * 三条路径共用同一个裸 {@code RawMethodInvoker}、同一方法索引与同一目标实例，一次基准只做一次调用，
 * 唯一变量是调用点的实参形态：定长入口 {@code intInvoke0(int, Object)}、变长入口 + 显式
 * {@code new Object[0]}、变长入口 + 共享私有空数组。分配指标由运行参数 {@code -prof gc} 给出。
 * <p>
 * 定长入口是接口 {@code default} 方法，聚合层 {@code MethodAccessors} 未提供对应入口，
 * 因此本基准只能落在机制层；数据不得与 {@code PF-002} / {@code PF-009} 的横向对照混比。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodTypedZeroArgEntryBenchmark {

    private static final String GETTER_NAME = "getIntValue";
    private static final int WRITE_VALUE = 100;
    /** 共享空数组对照路径复用同一实例，与定长入口内部复用的包内常量等价。 */
    private static final Object[] EMPTY = new Object[0];

    private TypedMethodEntity entity;
    private RawMethodInvoker rawMethodInvoker;
    private int getterIndex;

    /**
     * 准备实体、裸生成类实例与局部索引，并校验索引确实指向被测 getter。
     *
     * @throws ReflectiveOperationException 裸类实例化失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        entity = new TypedMethodEntity();
        entity.setIntValue(WRITE_VALUE);

        final Class<? extends RawMethodInvoker> invokerClass =
                MethodByteCodeInvokerGenerator.generateClass(TypedMethodEntity.class).orElseThrow(
                        () -> new IllegalStateException(
                                "Cannot generate raw MethodInvoker for " + TypedMethodEntity.class.getName()));
        rawMethodInvoker = invokerClass.getDeclaredConstructor().newInstance();

        final MethodGroup group = MethodGroup.of(TypedMethodEntity.class)
                .filterDeclared(TypedMethodEntity.class);
        getterIndex = indexOfMethod(group.method0List(), GETTER_NAME);
        if (getterIndex < 0) {
            throw new IllegalStateException("Cannot resolve raw local index for: " + GETTER_NAME);
        }
        // 三条路径共用该索引，先确认索引指向被测 getter，避免产出误导性数据
        if (rawMethodInvoker.intInvoke0(getterIndex, entity) != WRITE_VALUE) {
            throw new IllegalStateException("Raw getter index mismatch for: " + GETTER_NAME);
        }
    }

    /**
     * 在条目列表中按方法名查下标，下标即生成器 tableswitch 的局部入口序号。
     *
     * @param list       方法条目列表
     * @param methodName 目标方法名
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

    /** PF-013-01：定长入口，调用点不出现参数数组。 */
    @Benchmark
    public void fixedEntry(Blackhole blackhole) {
        blackhole.consume(rawMethodInvoker.intInvoke0(getterIndex, entity));
    }

    /** PF-013-02：变长入口 + 调用点每次新建零长数组。 */
    @Benchmark
    public void newArrayPerCall(Blackhole blackhole) {
        blackhole.consume(rawMethodInvoker.intInvoke(getterIndex, entity, new Object[0]));
    }

    /** PF-013-03：变长入口 + 共享空数组。 */
    @Benchmark
    public void sharedEmpty(Blackhole blackhole) {
        blackhole.consume(rawMethodInvoker.intInvoke(getterIndex, entity, EMPTY));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{
                MethodTypedZeroArgEntryBenchmark.class.getName(), "-prof", "gc"});
    }
}
