package com.github.archtiger.bytebean.core.jmh.invoker.constructor;

import cn.hutool.core.util.ReflectUtil;
import com.github.archtiger.bytebean.core.ConstructorAccessors;
import com.github.archtiger.bytebean.core.fixtures.entity.Constructor100Entity;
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
import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

/**
 * 100 参数构造器实例化性能对比（JMH 用例 PF-003）。
 * <p>
 * 五类方式横向对比：直接调用、传统反射、Hutool ReflectUtil、MethodHandle、ByteBean Accessor。
 * 本基准只测量「创建对象」的开销，不纳入字段读写方式；用例见 {@code docs/core/ConstructorInvokerJMH性能基准用例.md} PF-003。
 * <p>
 * 所有参数数组、构造器对象、方法句柄与索引都在 {@code @Setup} 中准备一次，
 * 基准方法内只做调用并用 {@link Blackhole} 消费返回实例，避免临时对象构造干扰测量。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 2)
@Measurement(iterations = 5, time = 2)
@Fork(1)
@State(Scope.Benchmark)
public class ConstructorInvoker100Benchmark {

    /** 基准参数个数，与夹具 {@link Constructor100Entity} 的构造器参数数量一致。 */
    private static final int PARAMETER_COUNT = 100;

    /** 100 个 int.class 组成的参数类型数组，用于反射 / MethodHandle / ByteBean 定位唯一构造器。 */
    private static final Class<?>[] PARAMETER_TYPES = new Class<?>[PARAMETER_COUNT];

    static {
        Arrays.fill(PARAMETER_TYPES, int.class);
    }

    /** 1..100 的装箱参数数组，在 Setup 中创建一次，所有反射类基准共用。 */
    private Object[] arguments;

    /** 传统反射构造器对象。 */
    private Constructor<Constructor100Entity> reflectiveConstructor;

    /** 绑定 100 参数构造器的 MethodHandle。 */
    private MethodHandle constructorHandle;

    /** ByteBean 聚合构造器访问器。 */
    private ConstructorAccessors byteBeanAccessors;

    /** 100 参数构造器在 ByteBean 索引空间中的位置。 */
    private int byteBeanConstructorIndex;

    /**
     * 一次性准备所有基准输入与访问句柄。
     *
     * @throws Throwable 构造器查找或句柄创建失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        arguments = new Object[PARAMETER_COUNT];
        for (int i = 0; i < PARAMETER_COUNT; i++) {
            arguments[i] = i + 1;
        }

        reflectiveConstructor = Constructor100Entity.class.getConstructor(PARAMETER_TYPES);
        reflectiveConstructor.setAccessible(true);

        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        constructorHandle = lookup.findConstructor(
                Constructor100Entity.class, MethodType.methodType(void.class, PARAMETER_TYPES));

        byteBeanAccessors = ConstructorAccessors.of(Constructor100Entity.class);
        byteBeanConstructorIndex = byteBeanAccessors.getConstructorIndexOrThrow(PARAMETER_TYPES);
    }

    /** 直接调用：编译期静态绑定，作为主基线。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        blackhole.consume(new Constructor100Entity(
                1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
                11, 12, 13, 14, 15, 16, 17, 18, 19, 20,
                21, 22, 23, 24, 25, 26, 27, 28, 29, 30,
                31, 32, 33, 34, 35, 36, 37, 38, 39, 40,
                41, 42, 43, 44, 45, 46, 47, 48, 49, 50,
                51, 52, 53, 54, 55, 56, 57, 58, 59, 60,
                61, 62, 63, 64, 65, 66, 67, 68, 69, 70,
                71, 72, 73, 74, 75, 76, 77, 78, 79, 80,
                81, 82, 83, 84, 85, 86, 87, 88, 89, 90,
                91, 92, 93, 94, 95, 96, 97, 98, 99, 100));
    }

    /** 传统反射：使用预先解析并 setAccessible 的 Constructor 对象。 */
    @Benchmark
    public void reflection(Blackhole blackhole) throws Exception {
        blackhole.consume(reflectiveConstructor.newInstance(arguments));
    }

    /** Hutool ReflectUtil：按参数数组反射实例化。 */
    @Benchmark
    public void hutool(Blackhole blackhole) {
        blackhole.consume(ReflectUtil.newInstance(Constructor100Entity.class, arguments));
    }

    /** MethodHandle：使用预先绑定的构造器句柄。 */
    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        blackhole.consume(constructorHandle.invokeWithArguments(arguments));
    }

    /** ByteBean Accessor：按参数类型定位索引后委托给底层构造器调用器。 */
    @Benchmark
    public void byteBean(Blackhole blackhole) {
        blackhole.consume(byteBeanAccessors.newInstance(byteBeanConstructorIndex, arguments));
    }

    /** 以完整类名运行该基准，避免与其他基准互相干扰。 */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{ConstructorInvoker100Benchmark.class.getName()});
    }
}
