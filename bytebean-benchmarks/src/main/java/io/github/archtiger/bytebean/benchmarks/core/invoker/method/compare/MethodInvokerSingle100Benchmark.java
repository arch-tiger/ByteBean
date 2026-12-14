package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.MethodAccessors;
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
import java.lang.invoke.VarHandle;
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/** 固定调用 getField5 + setField5 的单方法热点基准（PF-002 补充，N=100）。 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvokerSingle100Benchmark {

    private static final Integer WRITE_VALUE = 100;
    private static final Object[] NO_ARGS = new Object[0];
    private static final Object[] SETTER_ARGS = {WRITE_VALUE};

    private Field100Entity entity;
    private Method getterMethod;
    private Method setterMethod;
    private MethodHandle getterHandle;
    private MethodHandle setterHandle;
    private VarHandle readBackHandle;
    private MethodAccessors methodAccessors;
    private int getterIndex;
    private int setterIndex;

    /** 准备同一对 getter/setter 的反射、句柄、回读与 ByteBean 索引。 */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new Field100Entity();
        getterMethod = Field100Entity.class.getMethod("getField5");
        setterMethod = Field100Entity.class.getMethod("setField5", Integer.class);

        final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
                Field100Entity.class, MethodHandles.lookup());
        getterHandle = lookup.unreflect(getterMethod)
                .asType(MethodType.methodType(Object.class, Field100Entity.class));
        setterHandle = lookup.unreflect(setterMethod)
                .asType(MethodType.methodType(void.class, Field100Entity.class, Object.class));
        readBackHandle = lookup.findVarHandle(Field100Entity.class, "field5", Integer.class);
        readBackHandle.set(entity, WRITE_VALUE);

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
        blackhole.consume(readBackHandle.get(entity));
    }

    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        blackhole.consume(getterMethod.invoke(entity, NO_ARGS));
        setterMethod.invoke(entity, SETTER_ARGS);
        blackhole.consume(readBackHandle.get(entity));
    }

    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        blackhole.consume(getterHandle.invokeExact(entity));
        setterHandle.invokeExact(entity, (Object) WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    @Benchmark
    public void byteBean(Blackhole blackhole) {
        blackhole.consume(methodAccessors.invoke(getterIndex, entity));
        methodAccessors.invoke1(setterIndex, entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvokerSingle100Benchmark.class.getName()});
    }
}
