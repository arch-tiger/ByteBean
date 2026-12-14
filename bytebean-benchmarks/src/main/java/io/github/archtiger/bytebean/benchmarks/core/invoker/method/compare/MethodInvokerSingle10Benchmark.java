package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field10Entity;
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
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 单方法调用性能基准（JMH PF-002 补充，规模 N = 10）。
 * <p>
 * 固定调用 Field10Entity 的 getField5() + setField5(100)，
 * 与 MethodInvoker50Benchmark 的「批量遍历全部 2N 方法」场景形成正交。
 * 四种方式：DIRECT（编译期静态绑定）、REFLECT（Method.invoke）、
 * METHODHANDLE（invokeExact）、BYTEBEAN（MethodAccessors 索引分派）。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvokerSingle10Benchmark {

    /** 固定写入值，编译期常量避免运行时构造。 */
    private static final Integer WRITE_VALUE = 100;

    /** 基准实例。 */
    private Field10Entity entity;

    /** 预解析的 getField5 反射方法。 */
    private Method getterMethod;

    /** 预解析的 setField5 反射方法。 */
    private Method setterMethod;

    /** 预解析的 getField5 MethodHandle。 */
    private MethodHandle getterHandle;

    /** 预解析的 setField5 MethodHandle。 */
    private MethodHandle setterHandle;

    /** ByteBean 聚合方法访问器。 */
    private MethodAccessors methodAccessors;

    /** ByteBean 中 getField5 的索引。 */
    private int getterIndex;

    /** ByteBean 中 setField5 的索引。 */
    private int setterIndex;

    /** 一次性准备反射 Method、MethodHandle 与 ByteBean 索引。 */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new Field10Entity();

        getterMethod = Field10Entity.class.getMethod("getField5");
        setterMethod = Field10Entity.class.getMethod("setField5", Integer.class);
        getterMethod.setAccessible(true);
        setterMethod.setAccessible(true);

        final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(Field10Entity.class, MethodHandles.lookup());
        getterHandle = lookup.findVirtual(Field10Entity.class, "getField5", MethodType.methodType(Integer.class));
        setterHandle = lookup.findVirtual(Field10Entity.class, "setField5",
                MethodType.methodType(void.class, Integer.class));

        methodAccessors = Objects.requireNonNull(MethodAccessors.of(Field10Entity.class)).value();
        getterIndex = methodAccessors.indexOfMethod(getterMethod);
        setterIndex = methodAccessors.indexOfMethod(setterMethod);
        if (getterIndex < 0 || setterIndex < 0) {
            throw new IllegalStateException("Cannot find ByteBean index for getField5/setField5");
        }
    }

    /** DIRECT：编译期静态绑定，调用次数 = 1 getter + 1 setter。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        blackhole.consume(entity.getField5());
        entity.setField5(WRITE_VALUE);
    }

    /** REFLECT：Method.invoke。 */
    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        blackhole.consume(getterMethod.invoke(entity));
        setterMethod.invoke(entity, WRITE_VALUE);
    }

    /** METHODHANDLE：invokeExact。 */
    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        blackhole.consume(getterHandle.invokeExact(entity));
        setterHandle.invokeExact(entity, WRITE_VALUE);
    }

    /** BYTEBEAN：MethodAccessors 索引分派。 */
    @Benchmark
    public void byteBean(Blackhole blackhole) {
        blackhole.consume(methodAccessors.invoke(getterIndex, entity));
        methodAccessors.invoke(setterIndex, entity, WRITE_VALUE);
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvokerSingle10Benchmark.class.getName()});
    }
}
