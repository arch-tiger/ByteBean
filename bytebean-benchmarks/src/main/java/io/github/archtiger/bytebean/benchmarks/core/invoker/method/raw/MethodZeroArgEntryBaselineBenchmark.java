package io.github.archtiger.bytebean.benchmarks.core.invoker.method.raw;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.TypedMethodEntity;
import io.github.archtiger.bytebean.core.bytecode.method.MethodByteCodeInvokerGenerator;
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

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 零参调用跨版本对照基准（JMH 用例 PF-013 基线变体）。
 * <p>
 * 只使用改造前就存在的变长入口 {@code intInvoke(int, Object, Object...)}，因此同一份源码可在改造前基线与当前实现上
 * 编译运行。改造前调用零参方法只能二选一：每次新建零长数组，或复用共享空数组；改造后多出定长入口
 * （由 {@code MethodTypedZeroArgEntryBenchmark#fixedEntry} 在两侧同配置下测量）。
 * <p>
 * 口径见 {@code docs/core/性能基准/MethodTypedZeroArgEntryJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodZeroArgEntryBaselineBenchmark {

    private static final String GETTER_NAME = "getIntValue";
    private static final int WRITE_VALUE = 100;
    private static final Object[] EMPTY = new Object[0];

    private TypedMethodEntity entity;
    private RawMethodInvoker rawMethodInvoker;
    private int getterIndex;

    /**
     * 准备实体、裸生成类实例与局部索引，并校验索引指向被测 getter。
     *
     * @throws ReflectiveOperationException 裸类实例化失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        entity = new TypedMethodEntity();
        entity.setIntValue(WRITE_VALUE);

        final ByteCodeGenerateResult<Class<? extends RawMethodInvoker>> result =
                MethodByteCodeInvokerGenerator.generateClass(TypedMethodEntity.class);
        if (!result.ok()) {
            throw new IllegalStateException("Cannot generate raw MethodInvoker for " + TypedMethodEntity.class.getName());
        }
        rawMethodInvoker = result.invokerClass().getDeclaredConstructor().newInstance();

        final MethodGroup group = MethodGroup.of(TypedMethodEntity.class)
                .filterDeclared(TypedMethodEntity.class);
        getterIndex = indexOfMethod(group.method0List(), GETTER_NAME);
        if (getterIndex < 0) {
            throw new IllegalStateException("Cannot resolve raw local index for: " + GETTER_NAME);
        }
        if (rawMethodInvoker.intInvoke(getterIndex, entity, EMPTY) != WRITE_VALUE) {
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

    /** PF-013-06：变长入口 + 调用点每次新建零长数组（改造前可选写法）。 */
    @Benchmark
    public int newArrayPerCall() {
        return rawMethodInvoker.intInvoke(getterIndex, entity, new Object[0]);
    }

    /** PF-013-07：变长入口 + 共享空数组（改造前可选写法）。 */
    @Benchmark
    public int sharedEmpty() {
        return rawMethodInvoker.intInvoke(getterIndex, entity, EMPTY);
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodZeroArgEntryBaselineBenchmark.class.getName(), "-prof", "gc"});
    }
}
