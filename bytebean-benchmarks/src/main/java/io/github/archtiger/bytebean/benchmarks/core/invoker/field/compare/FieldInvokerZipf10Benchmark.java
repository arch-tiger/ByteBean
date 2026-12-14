package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import com.esotericsoftware.reflectasm.FieldAccess;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.benchmarks.core.ZipfSampler;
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

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 10 字段实体全部字段 Zipf(s=1.0) 分布热点集中访问性能对比。
 * 访问模式：每个 pattern 索引对应的字段 → get → set → get 回读。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldInvokerZipf10Benchmark {

    private static final int FIELD_COUNT = 10;
    private static final double ZIPF_S = 1.0;
    private static final int PATTERN_LEN = 10000;
    private static final long SEED = 0xC0FFEEL;
    private static final Object WRITE_VALUE = 42;

    private Field10Entity entity;
    private Field[] reflectFields;
    private VarHandle[] varHandles;
    private FieldAccess reflectasmAccess;
    private int[] reflectasmIndexes;
    private FieldAccessors byteBeanAccessors;
    private int[] byteBeanGetIndexes;
    private int[] byteBeanSetIndexes;
    private int[] pattern;

    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new Field10Entity();
        for (int i = 0; i < FIELD_COUNT; i++) {
            Field10Entity.class.getField("field" + (i + 1)).set(entity, i);
        }
        final Class<?> cls = Field10Entity.class;
        final MethodHandles.Lookup lookup =
                java.lang.invoke.MethodHandles.privateLookupIn(cls, java.lang.invoke.MethodHandles.lookup());
        reflectFields = new Field[FIELD_COUNT];
        varHandles = new VarHandle[FIELD_COUNT];
        reflectasmIndexes = new int[FIELD_COUNT];
        byteBeanGetIndexes = new int[FIELD_COUNT];
        byteBeanSetIndexes = new int[FIELD_COUNT];
        reflectasmAccess = FieldAccess.get(cls);
        byteBeanAccessors = Objects.requireNonNull(FieldAccessors.of(cls)).value();
        for (int i = 0; i < FIELD_COUNT; i++) {
            final String name = "field" + (i + 1);
            Field f = cls.getField(name);
            reflectFields[i] = f;
            varHandles[i] = lookup.findVarHandle(cls, name, f.getType());
            reflectasmIndexes[i] = reflectasmAccess.getIndex(name);
            byteBeanGetIndexes[i] = byteBeanAccessors.getterIndexOfField(f);
            byteBeanSetIndexes[i] = byteBeanAccessors.setterIndexOfField(f);
        }
        pattern = ZipfSampler.generate(FIELD_COUNT, PATTERN_LEN, ZIPF_S, SEED);
    }

    @Benchmark
    public void reflect(Blackhole blackhole) throws Throwable {
        final int[] p = pattern;
        for (int i = 0; i < p.length; i++) {
            final int idx = p[i];
            Field f = reflectFields[idx];
            f.set(entity, WRITE_VALUE);
            blackhole.consume(f.get(entity));
        }
    }

    @Benchmark
    public void varHandle(Blackhole blackhole) {
        final int[] p = pattern;
        for (int i = 0; i < p.length; i++) {
            final int idx = p[i];
            VarHandle vh = varHandles[idx];
            vh.set(entity, WRITE_VALUE);
            blackhole.consume(vh.get(entity));
        }
    }

    @Benchmark
    public void reflectasm(Blackhole blackhole) {
        final int[] p = pattern;
        for (int i = 0; i < p.length; i++) {
            final int idx = p[i];
            reflectasmAccess.set(entity, reflectasmIndexes[idx], WRITE_VALUE);
            blackhole.consume(reflectasmAccess.get(entity, reflectasmIndexes[idx]));
        }
    }

    @Benchmark
    public void byteBean(Blackhole blackhole) {
        final int[] p = pattern;
        for (int i = 0; i < p.length; i++) {
            final int idx = p[i];
            byteBeanAccessors.set(byteBeanSetIndexes[idx], entity, WRITE_VALUE);
            blackhole.consume(byteBeanAccessors.get(byteBeanGetIndexes[idx], entity));
        }
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvokerZipf10Benchmark.class.getName()});
    }
}
