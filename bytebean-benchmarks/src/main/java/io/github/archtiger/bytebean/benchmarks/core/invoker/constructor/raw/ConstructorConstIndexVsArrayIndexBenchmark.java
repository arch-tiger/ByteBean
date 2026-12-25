package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.raw;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.ConstructorMultiEntity;
import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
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
import java.lang.invoke.VarHandle;
import java.lang.reflect.Constructor;
import java.util.concurrent.TimeUnit;

/**
 * 常量 index vs 数组取出 index 调用形态受控对照（constructor 域，机制层）。
 * <p>
 * 与 field / method 两域同构：同一裸 {@link ConstructorInvoker}、同一被测构造器（2 参数构造器，
 * 多构造器夹具使 index 经 tableswitch 分派到不同分支），只变 index 的取用形态。
 * <ul>
 *   <li>{@link #finalIndex}：index 存 private 实例字段（@Setup 赋值一次），JIT 可折叠 tableswitch。</li>
 *   <li>{@link #arrayIndex}：index 从 {@code int[]} 取出，与批量遍历形态同构。</li>
 * </ul>
 * 两路径差值即「数组取出可变 index」相对「final 实例字段」的额外成本；{@link #direct} 为编译期直调下界。
 * 所有路径构造完成后统一回读 {@code sum} 字段交给 {@link Blackhole}，避免标量替换把直接调用优化成近乎零成本。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class ConstructorConstIndexVsArrayIndexBenchmark {

    /** 被测 2 参数构造器的参数数组，@Setup 预分配，所有路径共用同一份输入。 */
    private Object[] twoArgs;

    /** 回读 sum 字段的句柄，所有路径承担同一观测成本。 */
    private VarHandle sumHandle;

    private ConstructorInvoker rawConstructorInvoker;
    private Constructor<?> reflectConstructor;
    private MethodHandle reflectConstructorHandle;

    /** 常量 index 形态：private 实例字段，@Setup 赋值一次。 */
    private int finalIndex;

    /** 数组取出形态：index 存于数组，benchmark 内取出。 */
    private int[] indexSlot;

    /**
     * 准备参数数组、sum 回读句柄、反射构造器与句柄、裸生成类实例，运行时解析被测 2 参数构造器的局部索引并校验。
     *
     * @throws ReflectiveOperationException 类解析或句柄获取失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        final Class<?> entityClass = ConstructorMultiEntity.class;
        twoArgs = new Object[]{1, 2};
        sumHandle = MethodHandles.privateLookupIn(entityClass, MethodHandles.lookup())
                .findVarHandle(entityClass, "sum", int.class);

        reflectConstructor = entityClass.getConstructor(int.class, int.class);
        reflectConstructorHandle = MethodHandles.privateLookupIn(entityClass, MethodHandles.lookup())
                .findConstructor(entityClass,
                        java.lang.invoke.MethodType.methodType(void.class, int.class, int.class));

        rawConstructorInvoker = ConstructorByteCodeInvoker.of(entityClass).orElseThrow();

        // 2 参数构造器的局部索引：按参数类型 int,int 在构造器分组中解析
        finalIndex = ConstructorAccessors.of(entityClass)
                .orElseThrow()
                .indexOfParams(int.class, int.class);
        if (finalIndex < 0) {
            throw new IllegalStateException("Cannot resolve 2-param constructor index");
        }
        // 校验裸类入口索引确实指向被测 2 参数构造器
        Object instance = rawConstructorInvoker.newInstance(finalIndex, twoArgs);
        if (sumHandle.get(instance).equals(0)) {
            throw new IllegalStateException("Raw constructor index mismatch: sum = " + sumHandle.get(instance));
        }
        indexSlot = new int[]{finalIndex};
    }

    /** 编译期直调 2 参数构造器，理论下界，不参与胜负判定。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(new ConstructorMultiEntity(1, 2)));
    }

    /** 传统反射构造器。 */
    @Benchmark
    public void reflectNew(Blackhole blackhole) throws ReflectiveOperationException {
        blackhole.consume((int) sumHandle.get(reflectConstructor.newInstance(1, 2)));
    }

    /** MethodHandle 构造器。 */
    @Benchmark
    public void methodHandleNew(Blackhole blackhole) throws Throwable {
        blackhole.consume((int) sumHandle.get(reflectConstructorHandle.invoke(1, 2)));
    }

    /** 常量 index：private 实例字段，JIT 可折叠 tableswitch。 */
    @Benchmark
    public void finalIndex(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(rawConstructorInvoker.newInstance(finalIndex, twoArgs)));
    }

    /** 数组取出 index：与批量遍历形态同构，tableswitch 无法折叠。 */
    @Benchmark
    public void arrayIndex(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(rawConstructorInvoker.newInstance(indexSlot[0], twoArgs)));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{ConstructorConstIndexVsArrayIndexBenchmark.class.getName()});
    }
}
