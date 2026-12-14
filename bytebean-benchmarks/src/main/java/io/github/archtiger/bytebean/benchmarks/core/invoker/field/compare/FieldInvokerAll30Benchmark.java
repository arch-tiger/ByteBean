package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field30Entity;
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

import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 30 字段实体批量遍历 get/set 性能对比（JMH PF-001 补充）。
 * <p>
 * 遍历 field1..field30（跳过 primitiveField5），每个字段 GET→SET→GET。
 * 与 FieldInvokerAll10Benchmark 同构，仅规模不同。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldInvokerAll30Benchmark {

    private static final int FIELD_COUNT = 30;

    private Field30Entity instance;
    private Field[] fields;
    private int[] getterIndexes;
    private int[] setterIndexes;
    private FieldAccessors fieldAccessors;
    private VarHandle[] varHandles;

    @Setup(Level.Trial)
    public void setup() throws Throwable {
        instance = new Field30Entity();
        for (int i = 0; i < FIELD_COUNT; i++) {
            Field f = Field30Entity.class.getField("field" + (i + 1));
            f.setAccessible(true);
            f.set(instance, i * 100);
        }

        fields = new Field[FIELD_COUNT];
        getterIndexes = new int[FIELD_COUNT];
        setterIndexes = new int[FIELD_COUNT];
        varHandles = new VarHandle[FIELD_COUNT];

        fieldAccessors = Objects.requireNonNull(FieldAccessors.of(Field30Entity.class)).value();
        final java.lang.invoke.MethodHandles.Lookup lookup =
                java.lang.invoke.MethodHandles.privateLookupIn(Field30Entity.class, java.lang.invoke.MethodHandles.lookup());

        for (int i = 0; i < FIELD_COUNT; i++) {
            Field f = Field30Entity.class.getField("field" + (i + 1));
            fields[i] = f;
            getterIndexes[i] = fieldAccessors.getterIndexOfField(f);
            setterIndexes[i] = fieldAccessors.setterIndexOfField(f);
            if (getterIndexes[i] < 0 || setterIndexes[i] < 0) {
                throw new IllegalStateException("Cannot find ByteBean index for field: " + f.getName());
            }
            varHandles[i] = lookup.findVarHandle(Field30Entity.class, f.getName(), f.getType());
        }
    }

    @Benchmark
    public void direct(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            Object value = varHandles[i].get(instance);
            varHandles[i].set(instance, i * 200);
            blackhole.consume(varHandles[i].get(instance));
        }
    }

    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        for (int i = 0; i < FIELD_COUNT; i++) {
            Object value = fields[i].get(instance);
            fields[i].set(instance, i * 200);
            blackhole.consume(fields[i].get(instance));
        }
    }

    @Benchmark
    public void byteBean(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            Object value = fieldAccessors.get(getterIndexes[i], instance);
            fieldAccessors.set(setterIndexes[i], instance, i * 200);
            blackhole.consume(fieldAccessors.get(getterIndexes[i], instance));
        }
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvokerAll30Benchmark.class.getName()});
    }
}
