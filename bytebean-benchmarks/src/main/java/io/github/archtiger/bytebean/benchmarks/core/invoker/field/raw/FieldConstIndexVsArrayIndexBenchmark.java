package io.github.archtiger.bytebean.benchmarks.core.invoker.field.raw;

import com.esotericsoftware.reflectasm.FieldAccess;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.internal.bytecode.field.FieldByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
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
 * 常量 index vs 数组取出 index 调用形态受控对照（field 域，机制层）。
 * <p>
 * 同一裸 {@link FieldInvoker}、同一实体、同一被测字段（{@code field5}），只变 index 的取用形态；
 * 并列 REFLECT / VARHANDLE / REFLECTASM 三类传统访问路径作横向参照。
 * <ul>
 *   <li>{@link #finalIndex}：index 存 private 实例字段（@Setup 赋值一次），JIT 可折叠 tableswitch。</li>
 *   <li>{@link #arrayIndex}：index 从 {@code int[]} 取出，与 API 层 {@code fieldIndexes[i]} 遍历同构。</li>
 * </ul>
 * {@link #directGet} 为编译期直调下界，不参与胜负判定。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldConstIndexVsArrayIndexBenchmark {

    private static final String FIELD_NAME = "field5";
    private static final Integer INIT_VALUE = 42;

    private Field100Entity entity;
    private FieldInvoker rawFieldInvoker;
    private Field reflectField;
    private VarHandle varHandle;
    private FieldAccess reflectasmFieldAccess;
    private int reflectasmFieldIndex;

    /** 常量 index 形态：private 实例字段，@Setup 赋值一次。 */
    private int finalIndex;

    /** 数组取出形态：index 存于数组，benchmark 内取出。 */
    private int[] indexSlot;

    /**
     * 准备实体、反射字段、VarHandle、ReflectASM 索引与裸生成类实例，运行时解析被测字段索引并校验。
     *
     * @throws ReflectiveOperationException 类或字段解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        final Class<?> entityClass = Field100Entity.class;
        entity = new Field100Entity();
        entity.field5 = INIT_VALUE;

        reflectField = entityClass.getDeclaredField(FIELD_NAME);
        reflectField.setAccessible(true);
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, MethodHandles.lookup());
        varHandle = entityLookup.findVarHandle(entityClass, FIELD_NAME, Integer.class);

        reflectasmFieldAccess = FieldAccess.get(entityClass);
        reflectasmFieldIndex = reflectasmFieldAccess.getIndex(FIELD_NAME);
        if (reflectasmFieldIndex < 0) {
            throw new IllegalStateException("Cannot find field by ReflectASM: " + FIELD_NAME);
        }

        final Class<? extends FieldInvoker> invokerClass =
                FieldByteCodeInvokerGenerator.generateClass(entityClass).orElseThrow(
                        () -> new IllegalStateException("Cannot generate raw FieldInvoker for " + entityClass.getName()));
        rawFieldInvoker = invokerClass.getDeclaredConstructor().newInstance();

        final List<FieldAccessMeta> declaredFields = ByteBeanMemberResolver.resolveFields(entityClass)
                .stream()
                .filter(meta -> meta.field().getDeclaringClass() == entityClass)
                .toList();
        int idx = -1;
        for (int i = 0; i < declaredFields.size(); i++) {
            if (FIELD_NAME.equals(declaredFields.get(i).field().getName())) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            throw new IllegalStateException("Cannot resolve raw local index for: " + FIELD_NAME);
        }
        // 校验裸类入口索引指向被测字段
        if (!INIT_VALUE.equals(rawFieldInvoker.get(idx, entity))) {
            throw new IllegalStateException("Raw field index mismatch for: " + FIELD_NAME);
        }
        finalIndex = idx;
        indexSlot = new int[]{idx};
    }

    /** 编译期直调 getter，理论下界，不参与胜负判定。 */
    @Benchmark
    public void directGet(Blackhole blackhole) {
        blackhole.consume(entity.getField5());
    }

    /** 传统反射读。 */
    @Benchmark
    public void reflectGet(Blackhole blackhole) throws IllegalAccessException {
        blackhole.consume(reflectField.get(entity));
    }

    /** VarHandle 读，句柄为 static final 承载的常量形态。 */
    @Benchmark
    public void varHandleGet(Blackhole blackhole) {
        blackhole.consume(varHandle.get(entity));
    }

    /** ReflectASM 按索引读。 */
    @Benchmark
    public void reflectasmGet(Blackhole blackhole) {
        blackhole.consume(reflectasmFieldAccess.get(entity, reflectasmFieldIndex));
    }

    /** 常量 index：private 实例字段，JIT 可折叠 tableswitch。 */
    @Benchmark
    public void finalIndex(Blackhole blackhole) {
        blackhole.consume(rawFieldInvoker.get(finalIndex, entity));
    }

    /** 数组取出 index：与 API 层遍历形态同构，tableswitch 无法折叠。 */
    @Benchmark
    public void arrayIndex(Blackhole blackhole) {
        blackhole.consume(rawFieldInvoker.get(indexSlot[0], entity));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldConstIndexVsArrayIndexBenchmark.class.getName()});
    }
}
