package io.github.archtiger.bytebean.benchmarks.core.invoker.method.raw;

import com.esotericsoftware.reflectasm.MethodAccess;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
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

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 常量 index vs 数组取出 index 调用形态受控对照（JMH 用例 PF-020，机制层）。
 * <p>
 * 回答「API 层遍历基准（{@code getterIndexes[i]} 变量 index）的每方法成本里，有多少来自 index 从数组取出导致 JIT 无法折叠」。
 * 同一裸 {@link MethodInvoker}、同一实体、同一被测 getter（{@code getField5}），两种调用形态并列：
 * <ul>
 *   <li>{@link #finalIndex}：index 存于 private 实例字段（@Setup 赋值一次），benchmark 直接用，
 *       JIT 视为常量折叠 tableswitch。</li>
 *   <li>{@link #arrayIndex}：index 从 {@code int[]} 取出（运行时变量），与 API 层
 *       {@code MethodAccessors.invoke0(getterIndexes[i], entity)} 的遍历形态同构，tableswitch 无法折叠。</li>
 * </ul>
 * 两路径差值即「数组取出可变 index」相对「final 实例字段」的额外成本；{@link #directGet} 为编译期直调下界，不参与胜负判定。
 * 索引在 @Setup 运行时解析，不写字面量，避免 JMH State 初始化环境的索引漂移影响。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodConstIndexVsArrayIndexBenchmark {

    private static final String GETTER_NAME = "getField5";
    private static final Object[] NO_ARGS = new Object[0];

    private Field100Entity entity;
    private MethodInvoker rawMethodInvoker;
    private Method reflectGetter;
    private MethodHandle getterHandle;
    private MethodAccess reflectasmMethodAccess;
    private int reflectasmGetterIndex;

    /** 常量 index 形态：private 实例字段，@Setup 赋值一次。 */
    private int finalIndex;

    /** 数组取出形态：index 存于数组，benchmark 内取出。 */
    private int[] indexSlot;

    /**
     * 准备实体、反射方法、MethodHandle、ReflectASM 索引与裸生成类实例，运行时解析被测 getter 索引并校验。
     *
     * @throws ReflectiveOperationException 类或方法解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        final Class<?> entityClass = Field100Entity.class;
        entity = new Field100Entity();
        rawMethodInvoker = MethodByteCodeInvoker.of(entityClass).orElseThrow();

        reflectGetter = entityClass.getMethod(GETTER_NAME);
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        getterHandle = lookup.unreflect(reflectGetter)
                .asType(MethodType.methodType(Object.class, entityClass));

        reflectasmMethodAccess = MethodAccess.get(entityClass);
        reflectasmGetterIndex = reflectasmMethodAccess.getIndex(GETTER_NAME);
        if (reflectasmGetterIndex < 0) {
            throw new IllegalStateException("Cannot find getter by ReflectASM: " + GETTER_NAME);
        }

        final MethodGroup group = MethodGroup.of(entityClass).filterDeclared(entityClass);
        final int idx = indexOfMethod(group.method0List(), GETTER_NAME);
        if (idx < 0) {
            throw new IllegalStateException("Cannot resolve raw local index for: " + GETTER_NAME);
        }
        // 校验裸类入口索引指向被测 getter
        entity.setField5(100);
        if (!Integer.valueOf(100).equals(rawMethodInvoker.invoke0(idx, entity))) {
            throw new IllegalStateException("Raw getter index mismatch for: " + GETTER_NAME);
        }
        finalIndex = idx;
        indexSlot = new int[]{idx};
    }

    private static int indexOfMethod(List<MethodIdentify> list, String methodName) {
        for (int i = 0; i < list.size(); i++) {
            if (methodName.equals(list.get(i).access().method().getName())) {
                return i;
            }
        }
        return -1;
    }

    /** 编译期直调 getter，理论下界，不参与胜负判定。 */
    @Benchmark
    public void directGet(Blackhole blackhole) {
        blackhole.consume(entity.getField5());
    }

    /** 传统反射读。 */
    @Benchmark
    public void reflectGet(Blackhole blackhole) throws ReflectiveOperationException {
        blackhole.consume(reflectGetter.invoke(entity));
    }

    /** MethodHandle 读，句柄为 static final 承载的常量形态。 */
    @Benchmark
    public void methodHandleGet(Blackhole blackhole) throws Throwable {
        blackhole.consume(getterHandle.invoke(entity));
    }

    /** ReflectASM 按索引读。 */
    @Benchmark
    public void reflectasmGet(Blackhole blackhole) {
        blackhole.consume(reflectasmMethodAccess.invoke(entity, reflectasmGetterIndex, NO_ARGS));
    }

    /** 常量 index：private 实例字段，JIT 可折叠 tableswitch。 */
    @Benchmark
    public void finalIndex(Blackhole blackhole) {
        blackhole.consume(rawMethodInvoker.invoke0(finalIndex, entity));
    }

    /** 数组取出 index：与 API 层遍历形态同构，tableswitch 无法折叠。 */
    @Benchmark
    public void arrayIndex(Blackhole blackhole) {
        blackhole.consume(rawMethodInvoker.invoke0(indexSlot[0], entity));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodConstIndexVsArrayIndexBenchmark.class.getName()});
    }
}
