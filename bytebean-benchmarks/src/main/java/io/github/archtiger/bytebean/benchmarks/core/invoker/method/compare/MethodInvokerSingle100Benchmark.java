package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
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

/** 单方法调用性能基准（JMH PF-002 补充，规模 N = 100）。 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvokerSingle100Benchmark {

    private static final Integer WRITE_VALUE = 100;

    private Field100Entity entity;
    private Method getterMethod;
    private Method setterMethod;
    private MethodHandle getterHandle;
    private MethodHandle setterHandle;
    private MethodAccessors methodAccessors;
    private int getterIndex;
    private int setterIndex;

    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new Field100Entity();

        getterMethod = Field100Entity.class.getMethod("getField5");
        setterMethod = Field100Entity.class.getMethod("setField5", Integer.class);
        getterMethod.setAccessible(true);
        setterMethod.setAccessible(true);

        final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(Field100Entity.class, MethodHandles.lookup());
        getterHandle = lookup.findVirtual(Field100Entity.class, "getField5", MethodType.methodType(Integer.class));
        setterHandle = lookup.findVirtual(Field100Entity.class, "setField5",
                MethodType.methodType(void.class, Integer.class));

        methodAccessors = Objects.requireNonNull(MethodAccessors.of(Field100Entity.class)).value();
        getterIndex = methodAccessors.indexOfMethod(getterMethod);
        setterIndex = methodAccessors.indexOfMethod(setterMethod);
        if (getterIndex < 0 || setterIndex < 0) {
            throw new IllegalStateException("Cannot find ByteBean index for getField5/setField5");
        }
    }

    @Benchmark
    public void direct(Blackhole blackhole) {
        blackhole.consume(entity.getField5());
        entity.setField5(WRITE_VALUE);
    }

    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        blackhole.consume(getterMethod.invoke(entity));
        setterMethod.invoke(entity, WRITE_VALUE);
    }

    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        blackhole.consume(getterHandle.invokeExact(entity));
        setterHandle.invokeExact(entity, WRITE_VALUE);
    }

    @Benchmark
    public void byteBean(Blackhole blackhole) {
        blackhole.consume(methodAccessors.invoke(getterIndex, entity));
        methodAccessors.invoke(setterIndex, entity, WRITE_VALUE);
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvokerSingle100Benchmark.class.getName()});
    }
}
