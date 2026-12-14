package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import com.esotericsoftware.reflectasm.FieldAccess;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field10Entity;
import io.github.archtiger.bytebean.core.FieldAccessors;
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
 * 10 字段实体批量遍历 get/set 性能对比（JMH PF-001 补充）。
 * <p>
 * 按运行时索引遍历全部字段，每个字段依次 GET → SET → GET。
 * 四条动态路径共用同一实例、字段顺序、写入值和回读口径；DIRECT 理论下界由单字段基准覆盖。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldInvokerAll10Benchmark {

    private static final int FIELD_COUNT = 10;

    private Field10Entity instance;
    private Field[] fields;
    private VarHandle[] varHandles;
    private FieldAccess reflectasmAccess;
    private int[] reflectasmIndexes;
    private int[] getterIndexes;
    private int[] setterIndexes;
    private FieldAccessors fieldAccessors;
    private Integer[] writeValues;

    /** 准备全部字段对象、索引、句柄和预装箱写入值。 */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        instance = new Field10Entity();
        fields = new Field[FIELD_COUNT];
        varHandles = new VarHandle[FIELD_COUNT];
        reflectasmIndexes = new int[FIELD_COUNT];
        getterIndexes = new int[FIELD_COUNT];
        setterIndexes = new int[FIELD_COUNT];
        writeValues = new Integer[FIELD_COUNT];

        final Class<Field10Entity> entityClass = Field10Entity.class;
        final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
                entityClass, MethodHandles.lookup());
        reflectasmAccess = FieldAccess.get(entityClass);
        fieldAccessors = Objects.requireNonNull(FieldAccessors.of(entityClass)).value();

        for (int i = 0; i < FIELD_COUNT; i++) {
            final String name = "field" + (i + 1);
            final Field field = entityClass.getField(name);
            fields[i] = field;
            varHandles[i] = lookup.findVarHandle(entityClass, name, field.getType());
            reflectasmIndexes[i] = reflectasmAccess.getIndex(name);
            getterIndexes[i] = fieldAccessors.getterIndexOfField(field);
            setterIndexes[i] = fieldAccessors.setterIndexOfField(field);
            if (reflectasmIndexes[i] < 0 || getterIndexes[i] < 0 || setterIndexes[i] < 0) {
                throw new IllegalStateException("Cannot resolve field indexes: " + name);
            }
            writeValues[i] = i * 200;
            field.set(instance, i * 100);
        }
    }

    /** DIRECT：编译期静态绑定全部 getter/setter，理论下界。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        blackhole.consume(instance.getField1()); instance.setField1(writeValues[0]); blackhole.consume(instance.getField1());
        blackhole.consume(instance.getField2()); instance.setField2(writeValues[1]); blackhole.consume(instance.getField2());
        blackhole.consume(instance.getField3()); instance.setField3(writeValues[2]); blackhole.consume(instance.getField3());
        blackhole.consume(instance.getField4()); instance.setField4(writeValues[3]); blackhole.consume(instance.getField4());
        blackhole.consume(instance.getField5()); instance.setField5(writeValues[4]); blackhole.consume(instance.getField5());
        blackhole.consume(instance.getField6()); instance.setField6(writeValues[5]); blackhole.consume(instance.getField6());
        blackhole.consume(instance.getField7()); instance.setField7(writeValues[6]); blackhole.consume(instance.getField7());
        blackhole.consume(instance.getField8()); instance.setField8(writeValues[7]); blackhole.consume(instance.getField8());
        blackhole.consume(instance.getField9()); instance.setField9(writeValues[8]); blackhole.consume(instance.getField9());
        blackhole.consume(instance.getField10()); instance.setField10(writeValues[9]); blackhole.consume(instance.getField10());
    }

    /** VARHANDLE：按预解析句柄遍历全部字段。 */
    @Benchmark
    public void varHandle(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            VarHandle handle = varHandles[i];
            blackhole.consume(handle.get(instance));
            handle.set(instance, writeValues[i]);
            blackhole.consume(handle.get(instance));
        }
    }

    /** REFLECT：按预解析 Field 遍历全部字段。 */
    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        for (int i = 0; i < FIELD_COUNT; i++) {
            Field field = fields[i];
            blackhole.consume(field.get(instance));
            field.set(instance, writeValues[i]);
            blackhole.consume(field.get(instance));
        }
    }

    /** REFLECTASM：按预解析索引遍历全部字段。 */
    @Benchmark
    public void reflectasm(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            int index = reflectasmIndexes[i];
            blackhole.consume(reflectasmAccess.get(instance, index));
            reflectasmAccess.set(instance, index, writeValues[i]);
            blackhole.consume(reflectasmAccess.get(instance, index));
        }
    }

    /** BYTEBEAN：按统一索引遍历全部字段。 */
    @Benchmark
    public void byteBean(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(fieldAccessors.get(getterIndexes[i], instance));
            fieldAccessors.set(setterIndexes[i], instance, writeValues[i]);
            blackhole.consume(fieldAccessors.get(getterIndexes[i], instance));
        }
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvokerAll10Benchmark.class.getName()});
    }
}
