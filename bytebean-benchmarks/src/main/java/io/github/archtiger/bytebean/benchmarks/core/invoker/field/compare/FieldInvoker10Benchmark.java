package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import com.esotericsoftware.reflectasm.FieldAccess;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field10Entity;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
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
import java.util.concurrent.TimeUnit;

/** 单字段读写性能基准（PF-001，N=10）；五条路径固定访问 field5，写后统一 VarHandle 回读。 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldInvoker10Benchmark {

    private static final String FIELD_NAME = "field5";
    private static final String PRIMITIVE_FIELD_NAME = "primitiveField5";
    private static final Integer WRITE_VALUE = 999;
    private static final Integer INIT_VALUE = 42;
    private static final int PRIMITIVE_WRITE_VALUE = 999;
    private static final int PRIMITIVE_INIT_VALUE = 42;
    private static final VarHandle VAR_HANDLE;
    private static final VarHandle PRIMITIVE_VAR_HANDLE;

    static {
        try {
            final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
                    Field10Entity.class, MethodHandles.lookup());
            VAR_HANDLE = lookup.findVarHandle(Field10Entity.class, FIELD_NAME, Integer.class);
            PRIMITIVE_VAR_HANDLE = lookup.findVarHandle(
                    Field10Entity.class, PRIMITIVE_FIELD_NAME, int.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private Field10Entity entity;
    private Field reflectField;
    private Field reflectPrimitiveField;
    private FieldAccess reflectasmFieldAccess;
    private int reflectasmFieldIndex;
    private FieldAccessors fieldAccessors;
    private int fieldIndex;
    private int setterIndex;
    private int primitiveFieldIndex;
    private int primitiveSetterIndex;
    private FieldInvoker rawFieldInvoker;
    private int rawFieldIndex;
    private int rawSetterIndex;
    private int rawPrimitiveFieldIndex;
    private int rawPrimitiveSetterIndex;
    private FieldVarHandleInvoker varHandleInvoker;

    /** 准备实体、反射字段、ReflectASM 与 ByteBean 索引。 */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        final Class<Field10Entity> entityClass = Field10Entity.class;
        entity = new Field10Entity();
        entity.field5 = INIT_VALUE;
        entity.primitiveField5 = PRIMITIVE_INIT_VALUE;

        reflectField = entityClass.getDeclaredField(FIELD_NAME);
        reflectField.setAccessible(true);
        reflectPrimitiveField = entityClass.getDeclaredField(PRIMITIVE_FIELD_NAME);
        reflectPrimitiveField.setAccessible(true);

        reflectasmFieldAccess = FieldAccess.get(entityClass);
        reflectasmFieldIndex = reflectasmFieldAccess.getIndex(FIELD_NAME);
        fieldAccessors = FieldAccessors.of(entityClass).orElseThrow();
        fieldIndex = fieldAccessors.getterIndexOfName(FIELD_NAME);
        setterIndex = fieldAccessors.setterIndexOfNameAndType(FIELD_NAME, Integer.class);
        primitiveFieldIndex = fieldAccessors.getterIndexOfNameAndType(PRIMITIVE_FIELD_NAME, int.class);
        primitiveSetterIndex = fieldAccessors.setterIndexOfNameAndType(PRIMITIVE_FIELD_NAME, int.class);

        // 基础 invoker 直调：与聚合层同一缓存单例，当前类局部索引 == 统一索引（seg=0）
        rawFieldInvoker = FieldByteCodeInvoker.of(entityClass).orElseThrow();
        rawFieldIndex = fieldIndex;
        rawSetterIndex = setterIndex;
        rawPrimitiveFieldIndex = primitiveFieldIndex;
        rawPrimitiveSetterIndex = primitiveSetterIndex;

        // VarHandle 回退 invoker：同索引对比完整回退路径（checkIndex + 数组寻址）
        varHandleInvoker = FieldVarHandleInvoker.of(entityClass).orElseThrow();

        if (reflectasmFieldIndex < 0 || fieldIndex < 0 || setterIndex < 0
                || primitiveFieldIndex < 0 || primitiveSetterIndex < 0) {
            throw new IllegalStateException("Cannot resolve field indexes");
        }
    }

    /** PF-001-01：直接读。 */
    @Benchmark
    public void directGet(Blackhole blackhole) {
        blackhole.consume(entity.getField5());
    }

    /** PF-001-02：直接写后统一 VarHandle 回读防死代码消除。 */
    @Benchmark
    public void directSet(Blackhole blackhole) {
        entity.setField5(WRITE_VALUE);
        blackhole.consume(VAR_HANDLE.get(entity));
    }

    /** PF-001-03：反射读。 */
    @Benchmark
    public void reflectGet(Blackhole blackhole) throws IllegalAccessException {
        blackhole.consume(reflectField.get(entity));
    }

    /** PF-001-03：反射写后统一 VarHandle 回读。 */
    @Benchmark
    public void reflectSet(Blackhole blackhole) throws IllegalAccessException {
        reflectField.set(entity, WRITE_VALUE);
        blackhole.consume(VAR_HANDLE.get(entity));
    }

    /** PF-001-05：VarHandle 读。 */
    @Benchmark
    public void varHandleGet(Blackhole blackhole) {
        blackhole.consume(VAR_HANDLE.get(entity));
    }

    /** PF-001-05：VarHandle 写后用同一句柄回读。 */
    @Benchmark
    public void varHandleSet(Blackhole blackhole) {
        VAR_HANDLE.set(entity, WRITE_VALUE);
        blackhole.consume(VAR_HANDLE.get(entity));
    }

    /** PF-001-04：ReflectASM 按索引读。 */
    @Benchmark
    public void reflectasmGet(Blackhole blackhole) {
        blackhole.consume(reflectasmFieldAccess.get(entity, reflectasmFieldIndex));
    }

    /** PF-001-04：ReflectASM 写后统一 VarHandle 回读。 */
    @Benchmark
    public void reflectasmSet(Blackhole blackhole) {
        reflectasmFieldAccess.set(entity, reflectasmFieldIndex, WRITE_VALUE);
        blackhole.consume(VAR_HANDLE.get(entity));
    }

    /** PF-001-07：ByteBean 按统一索引读。 */
    @Benchmark
    public void byteBeanGet(Blackhole blackhole) {
        blackhole.consume(fieldAccessors.get(fieldIndex, entity));
    }

    /** PF-001-07：ByteBean 写后统一 VarHandle 回读。 */
    @Benchmark
    public void byteBeanSet(Blackhole blackhole) {
        fieldAccessors.set(setterIndex, entity, WRITE_VALUE);
        blackhole.consume(VAR_HANDLE.get(entity));
    }

    /** PF-001-09：int 字段直接读。 */
    @Benchmark
    public void directPrimitiveGet(Blackhole blackhole) {
        blackhole.consume(entity.getPrimitiveField5());
    }

    /** PF-001-09：int 字段直接写后统一 VarHandle 回读。 */
    @Benchmark
    public void directPrimitiveSet(Blackhole blackhole) {
        entity.setPrimitiveField5(PRIMITIVE_WRITE_VALUE);
        blackhole.consume(PRIMITIVE_VAR_HANDLE.get(entity));
    }

    /** PF-001-10：int 字段反射读，如实记录自动装箱。 */
    @Benchmark
    public void reflectPrimitiveGet(Blackhole blackhole) throws IllegalAccessException {
        blackhole.consume(reflectPrimitiveField.get(entity));
    }

    /** PF-001-10：int 字段反射写后统一 VarHandle 回读。 */
    @Benchmark
    public void reflectPrimitiveSet(Blackhole blackhole) throws IllegalAccessException {
        reflectPrimitiveField.set(entity, PRIMITIVE_WRITE_VALUE);
        blackhole.consume(PRIMITIVE_VAR_HANDLE.get(entity));
    }

    /** PF-001-11：int 字段 VarHandle 读。 */
    @Benchmark
    public void varHandlePrimitiveGet(Blackhole blackhole) {
        blackhole.consume(PRIMITIVE_VAR_HANDLE.get(entity));
    }

    /** PF-001-11：int 字段 VarHandle 写后同一句柄回读。 */
    @Benchmark
    public void varHandlePrimitiveSet(Blackhole blackhole) {
        PRIMITIVE_VAR_HANDLE.set(entity, PRIMITIVE_WRITE_VALUE);
        blackhole.consume(PRIMITIVE_VAR_HANDLE.get(entity));
    }

    /** PF-001-12：ByteBean int 特化读。 */
    @Benchmark
    public void byteBeanPrimitiveGet(Blackhole blackhole) {
        blackhole.consume(fieldAccessors.getInt(primitiveFieldIndex, entity));
    }

    /** PF-001-12：ByteBean int 特化写后统一 VarHandle 回读。 */
    @Benchmark
    public void byteBeanPrimitiveSet(Blackhole blackhole) {
        fieldAccessors.setInt(primitiveSetterIndex, entity, PRIMITIVE_WRITE_VALUE);
        blackhole.consume(PRIMITIVE_VAR_HANDLE.get(entity));
    }

    /** PF-001-13：ByteBean 基础 invoker 直调读（无聚合路由）。 */
    @Benchmark
    public void byteBeanRawGet(Blackhole blackhole) {
        blackhole.consume(rawFieldInvoker.get(rawFieldIndex, entity));
    }

    /** PF-001-13：ByteBean 基础 invoker 直调写后统一 VarHandle 回读。 */
    @Benchmark
    public void byteBeanRawSet(Blackhole blackhole) {
        rawFieldInvoker.set(rawSetterIndex, entity, WRITE_VALUE);
        blackhole.consume(VAR_HANDLE.get(entity));
    }

    /** PF-001-14：ByteBean 基础 invoker 直调 int 特化读。 */
    @Benchmark
    public void byteBeanRawPrimitiveGet(Blackhole blackhole) {
        blackhole.consume(rawFieldInvoker.getInt(rawPrimitiveFieldIndex, entity));
    }

    /** PF-001-14：ByteBean 基础 invoker 直调 int 特化写后统一 VarHandle 回读。 */
    @Benchmark
    public void byteBeanRawPrimitiveSet(Blackhole blackhole) {
        rawFieldInvoker.setInt(rawPrimitiveSetterIndex, entity, PRIMITIVE_WRITE_VALUE);
        blackhole.consume(PRIMITIVE_VAR_HANDLE.get(entity));
    }

    /** PF-001-15：VarHandle 回退 invoker 按索引读（完整路径：checkIndex + 数组寻址 + VarHandle.get）。 */
    @Benchmark
    public void varHandleFallbackGet(Blackhole blackhole) {
        blackhole.consume(varHandleInvoker.get(rawFieldIndex, entity));
    }

    /** PF-001-15：VarHandle 回退 invoker 按索引写后统一 VarHandle 回读。 */
    @Benchmark
    public void varHandleFallbackSet(Blackhole blackhole) {
        varHandleInvoker.set(rawSetterIndex, entity, WRITE_VALUE);
        blackhole.consume(VAR_HANDLE.get(entity));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvoker10Benchmark.class.getName()});
    }
}
