package io.github.archtiger.bytebean.benchmarks.core.invoker.field.raw;

import com.esotericsoftware.reflectasm.FieldAccess;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.bytecode.field.FieldByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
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
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 单字段裸调用机制基准（JMH 用例 PF-008，机制层）。
 * <p>
 * ByteBean 侧用 {@link FieldByteCodeInvokerGenerator} 产出的裸 {@link RawFieldInvoker}：
 * 方法体只含实例 checkcast + tableswitch，不经过 {@code FieldAccessors} 的统一索引路由、
 * 前缀段判断与边界校验。与 REFLECT / VARHANDLE / REFLECTASM 在同一字段、同一写入值与
 * 同一回读口径下做同构对比，回答「字节码头调用机制本身是否比反射慢」。
 * <p>
 * 与 API 层 {@code FieldInvoker100Benchmark} 的数据不得混比；差值即聚合层功能开销。
 * 用例定义见 {@code docs/core/性能基准/FieldRawInvokerJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldRawInvokerBenchmark {

    private static final String FIELD_NAME = "field5";
    private static final Integer WRITE_VALUE = 999;
    private static final Integer INIT_VALUE = 42;

    private Field100Entity entity;
    private Field reflectField;
    private VarHandle varHandle;
    private VarHandle readBackHandle;
    private FieldAccess reflectasmFieldAccess;
    private int reflectasmFieldIndex;
    private RawFieldInvoker rawFieldInvoker;
    private int rawFieldIndex;

    /**
     * 准备实体、反射字段、JDK 句柄、ReflectASM 索引与 ByteBean 裸生成类实例。
     * 裸类局部索引按生成器同源的字段列表下标解析，避免声明顺序外的口径差异。
     *
     * @throws ReflectiveOperationException 反射字段或裸类实例化失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        final Class<?> entityClass = Field100Entity.class;
        entity = new Field100Entity();
        entity.field5 = INIT_VALUE;

        reflectField = entityClass.getDeclaredField(FIELD_NAME);
        reflectField.setAccessible(true);

        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        varHandle = entityLookup.findVarHandle(entityClass, FIELD_NAME, Integer.class);
        readBackHandle = entityLookup.findVarHandle(entityClass, FIELD_NAME, Integer.class);

        reflectasmFieldAccess = FieldAccess.get(entityClass);
        reflectasmFieldIndex = reflectasmFieldAccess.getIndex(FIELD_NAME);
        if (reflectasmFieldIndex < 0) {
            throw new IllegalStateException("Cannot find field by ReflectASM: " + FIELD_NAME);
        }

        final ByteCodeGenerateResult<Class<? extends RawFieldInvoker>> result =
                FieldByteCodeInvokerGenerator.generateClass(entityClass);
        if (!result.ok()) {
            throw new IllegalStateException("Cannot generate raw FieldInvoker for " + entityClass.getName());
        }
        rawFieldInvoker = result.invokerClass().getDeclaredConstructor().newInstance();

        final List<FieldAccessMeta> declaredFields = ByteBeanMemberResolver.resolveFields(entityClass)
                .stream()
                .filter(meta -> meta.field().getDeclaringClass() == entityClass)
                .toList();
        rawFieldIndex = -1;
        for (int i = 0; i < declaredFields.size(); i++) {
            if (FIELD_NAME.equals(declaredFields.get(i).field().getName())) {
                rawFieldIndex = i;
                break;
            }
        }
        if (rawFieldIndex < 0) {
            throw new IllegalStateException("Cannot resolve raw local index for: " + FIELD_NAME);
        }
        // 校验裸类索引确实指向被测字段，解析错位时快速失败，避免产出误导性数据
        if (!INIT_VALUE.equals(rawFieldInvoker.get(rawFieldIndex, entity))) {
            throw new IllegalStateException("Raw field index mismatch for: " + FIELD_NAME);
        }
    }

    /** PF-008-06：直接调用 getter，理论下界。 */
    @Benchmark
    public Object directGet() {
        return entity.getField5();
    }

    /** PF-008-06：直接调用 setter，统一句柄回读。 */
    @Benchmark
    public void directSet(Blackhole blackhole) {
        entity.setField5(WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /** PF-008-03：传统反射读。 */
    @Benchmark
    public Object reflectGet() throws IllegalAccessException {
        return reflectField.get(entity);
    }

    /** PF-008-03：传统反射写。 */
    @Benchmark
    public void reflectSet(Blackhole blackhole) throws IllegalAccessException {
        reflectField.set(entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /** PF-008-04：VarHandle 读。 */
    @Benchmark
    public Object varHandleGet() {
        return varHandle.get(entity);
    }

    /** PF-008-04：VarHandle 写。 */
    @Benchmark
    public void varHandleSet(Blackhole blackhole) {
        varHandle.set(entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /** PF-008-05：ReflectASM 按索引读。 */
    @Benchmark
    public Object reflectasmGet() {
        return reflectasmFieldAccess.get(entity, reflectasmFieldIndex);
    }

    /** PF-008-05：ReflectASM 按索引写。 */
    @Benchmark
    public void reflectasmSet(Blackhole blackhole) {
        reflectasmFieldAccess.set(entity, reflectasmFieldIndex, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /** PF-008-01：ByteBean 裸生成类按局部索引读。 */
    @Benchmark
    public Object byteBeanRawGet() {
        return rawFieldInvoker.get(rawFieldIndex, entity);
    }

    /** PF-008-02：ByteBean 裸生成类按局部索引写，统一句柄回读。 */
    @Benchmark
    public void byteBeanRawSet(Blackhole blackhole) {
        rawFieldInvoker.set(rawFieldIndex, entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldRawInvokerBenchmark.class.getName()});
    }
}
