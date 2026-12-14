package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import io.github.archtiger.bytebean.core.FieldAccessors;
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

import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 10 字段实体批量遍历 get/set 性能对比（JMH PF-001 补充）。
 * <p>
 * 遍历全部 N 个字段：每个字段依次 GET → SET → 回读 GET，
 * 与原有「单字段」基准（FieldInvoker10Benchmark）形成正交场景。
 * 公平性：四种路径共用同一实例与同一字段列表。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldInvokerAll10Benchmark {

    /** 实体字段总数。 */
    private static final int FIELD_COUNT = 10;

    /** 基准实例，benchmark 循环中反复读写该实例的全部字段。 */
    private Field10Entity instance;

    /** 全部 FIELD_COUNT 个字段的反射对象（与声明顺序一致）。 */
    private Field[] fields;

    /** 每个字段的 ByteBean getter 索引。 */
    private int[] getterIndexes;

    /** 每个字段的 ByteBean setter 索引。 */
    private int[] setterIndexes;

    /** ByteBean 聚合字段访问器。 */
    private FieldAccessors fieldAccessors;

    /** VarHandle 数组，每个字段一个。 */
    private VarHandle[] varHandles;

    /**
     * 一次性准备反射 Field 对象、ByteBean 索引与 VarHandle。
     */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        instance = new Field10Entity();
        // 初始化字段值，让 SET 有意义
        for (int i = 0; i < FIELD_COUNT; i++) {
            Field f = Field10Entity.class.getField("field" + (i + 1));
            f.setAccessible(true);
            f.set(instance, i * 100);
        }

        fields = new Field[FIELD_COUNT];
        getterIndexes = new int[FIELD_COUNT];
        setterIndexes = new int[FIELD_COUNT];
        varHandles = new VarHandle[FIELD_COUNT];

        fieldAccessors = Objects.requireNonNull(FieldAccessors.of(Field10Entity.class)).value();

        final java.lang.invoke.MethodHandles.Lookup lookup =
                java.lang.invoke.MethodHandles.privateLookupIn(Field10Entity.class, java.lang.invoke.MethodHandles.lookup());

        for (int i = 0; i < FIELD_COUNT; i++) {
            Field f = Field10Entity.class.getField("field" + (i + 1));
            fields[i] = f;
            getterIndexes[i] = fieldAccessors.getterIndexOfField(f);
            setterIndexes[i] = fieldAccessors.setterIndexOfField(f);
            if (getterIndexes[i] < 0 || setterIndexes[i] < 0) {
                throw new IllegalStateException("Cannot find ByteBean index for field: " + f.getName());
            }
            varHandles[i] = lookup.findVarHandle(Field10Entity.class, f.getName(), f.getType());
        }
    }

    // ===================== DIRECT (VarHandle) =====================

    /** 用 VarHandle 遍历全部 FIELD_COUNT 个字段 GET→SET→GET。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            Object value = varHandles[i].get(instance);
            varHandles[i].set(instance, i * 200);
            blackhole.consume(varHandles[i].get(instance));
        }
    }

    // ===================== REFLECT =====================

    /** 用反射 Field 对象遍历全部字段 GET→SET→GET。 */
    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        for (int i = 0; i < FIELD_COUNT; i++) {
            Object value = fields[i].get(instance);
            fields[i].set(instance, i * 200);
            blackhole.consume(fields[i].get(instance));
        }
    }

    // ===================== BYTEBEAN =====================

    /** 用 ByteBean FieldAccessors 遍历全部字段 GET→SET→GET。 */
    @Benchmark
    public void byteBean(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            Object value = fieldAccessors.get(getterIndexes[i], instance);
            fieldAccessors.set(setterIndexes[i], instance, i * 200);
            blackhole.consume(fieldAccessors.get(getterIndexes[i], instance));
        }
    }

    /** 以完整类名运行该基准。 */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvokerAll10Benchmark.class.getName()});
    }
}
