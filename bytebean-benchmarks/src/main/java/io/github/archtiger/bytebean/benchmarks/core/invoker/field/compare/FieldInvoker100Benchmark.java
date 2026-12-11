package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import com.esotericsoftware.reflectasm.FieldAccess;
import io.github.archtiger.bytebean.core.FieldAccessors;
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

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 单字段读 / 写性能基准（JMH 用例 PF-001，规模 N = 100）。
 * <p>
 * 五种访问方式横向对比：DIRECT（直接调用 getter / setter，主基线）、REFLECT（传统反射）、
 * VARHANDLE（JDK 原生 VarHandle）、REFLECTASM（ReflectASM FieldAccess）、BYTEBEAN（FieldAccessors）。
 * 被测字段固定为 {@code field5}，所有路径共用同一实体与同一写入值。
 * <p>
 * 规模按 Bean 场景统一区间选取（10 / 100 / 200 / 250），与构造器参数数、方法数（2N）共用同一字段数 N，便于三域横向对照；改动依据见 docs/测试规范.md 4.2.1。原 465 / 1000 超出 JVM 254 参数槽上限，不再进入横向对照，由 PF-006 单独覆盖。
 * 写入路径统一消费实体状态字段，避免 JIT 将写操作消除；用例定义与判定标准见
 * {@code docs/性能基准/FieldInvokerJMH性能基准用例.md}。
 *
 * @author ZIJIDELU
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@State(Scope.Benchmark)
public class FieldInvoker100Benchmark {

    /** 五种方式共同读写的字段名。 */
    private static final String FIELD_NAME = "field5";

    /** 预先装箱的写入值，避免基准方法内构造临时对象。 */
    private static final Integer WRITE_VALUE = 999;

    /** 字段初始真实值，避免读基准全程读 null 被常量折叠。 */
    private static final Integer INIT_VALUE = 42;

    /** 五种方式共用的实体实例。 */
    private Field100Entity entity;

    /** 预热后的反射字段对象。 */
    private Field reflectField;

    /** JDK 原生 VarHandle，由 privateLookupIn 取得实体 nest 权限后创建。 */
    private VarHandle varHandle;

    /** 所有写路径统一回读字段状态的句柄，口径与写路径解耦。 */
    private VarHandle readBackHandle;

    /** 预分配的反射参数数组，避免 Method.invoke 每次调用时创建 varargs 数组。 */
    private Object[] setterArgs;

    /** ReflectASM 字段访问器与 field5 的索引。 */
    private FieldAccess reflectasmFieldAccess;
    private int reflectasmFieldIndex;

    /** ByteBean 字段访问器与 field5 的统一索引。 */
    private FieldAccessors fieldAccessors;
    private int fieldIndex;

    /**
     * 一次性准备实体并解析反射字段、JDK 句柄与 ByteBean 索引，基准方法内不做准备工作。
     *
     * @throws ReflectiveOperationException 字段或方法解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        // 所有访问路径共用同一个手写实体 Class 与实例
        final Class<?> entityClass = Field100Entity.class;
        entity = new Field100Entity();

        reflectField = entityClass.getDeclaredField(FIELD_NAME);
        reflectField.setAccessible(true);

        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        varHandle = entityLookup
                .findVarHandle(entityClass, FIELD_NAME, Integer.class);
        setterArgs = new Object[]{WRITE_VALUE};

        reflectasmFieldAccess = FieldAccess.get(entityClass);
        reflectasmFieldIndex = reflectasmFieldAccess.getIndex(FIELD_NAME);
        if (reflectasmFieldIndex < 0) {
            throw new IllegalStateException("Cannot find field by ReflectASM: " + FIELD_NAME);
        }

        fieldAccessors = Objects.requireNonNull(FieldAccessors.of(entityClass)).value();
        fieldIndex = fieldAccessors.getterIndexOfName(FIELD_NAME);
        // 查询入口只返回 -1；初始化阶段快速失败，避免基准使用无效索引
        if (fieldIndex < 0) {
            throw new IllegalStateException("Cannot find field: " + FIELD_NAME);
        }
        // 读基准消费真实字段状态，避免全 null 被常量折叠；与写入值不同以便区分读/写态
        entity.field5 = INIT_VALUE;
        // 回读句柄与被测 varHandle 独立创建，写路径不复用同一变量
        readBackHandle = entityLookup.findVarHandle(entityClass, FIELD_NAME, Integer.class);
    }

    /**
     * PF-001-01：直接调用 getter，主基线。
     *
     * @return 字段当前值
     */
    @Benchmark
    public Object directGet() {
        return entity.getField5();
    }

    /**
     * PF-001-02：直接调用 setter，随后消费状态字段防止写操作被消除。
     *
     * @param blackhole 消费写入后的字段值
     */
    @Benchmark
    public void directSet(Blackhole blackhole) {
        entity.setField5(WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /**
     * PF-001-03：传统反射读。
     *
     * @return 字段当前值
     * @throws IllegalAccessException 反射读取失败时抛出
     */
    @Benchmark
    public Object reflectGet() throws IllegalAccessException {
        return reflectField.get(entity);
    }

    /**
     * PF-001-03：传统反射写。
     *
     * @param blackhole 消费写入后的字段值
     * @throws IllegalAccessException 反射写入失败时抛出
     */
    @Benchmark
    public void reflectSet(Blackhole blackhole) throws IllegalAccessException {
        reflectField.set(entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /**
     * PF-001-05：JDK 原生 VarHandle 读。
     *
     * @return 字段当前值
     */
    @Benchmark
    public Object varHandleGet() {
        return varHandle.get(entity);
    }

    /**
     * PF-001-05：JDK 原生 VarHandle 写。
     *
     * @param blackhole 消费写入后的字段值
     */
    @Benchmark
    public void varHandleSet(Blackhole blackhole) {
        varHandle.set(entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /**
     * PF-001-04：ReflectASM FieldAccess 按索引读。
     *
     * @return 字段当前值
     */
    @Benchmark
    public Object reflectasmGet() {
        return reflectasmFieldAccess.get(entity, reflectasmFieldIndex);
    }

    /**
     * PF-001-04：ReflectASM FieldAccess 按索引写，统一 VarHandle 回读。
     *
     * @param blackhole 消费写入后的字段值
     */
    @Benchmark
    public void reflectasmSet(Blackhole blackhole) {
        reflectasmFieldAccess.set(entity, reflectasmFieldIndex, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /**
     * PF-001-07：ByteBean FieldAccessors 按索引读。
     *
     * @return 字段当前值
     */
    @Benchmark
    public Object byteBeanGet() {
        return fieldAccessors.get(fieldIndex, entity);
    }

    /**
     * PF-001-07：ByteBean FieldAccessors 按索引写。
     *
     * @param blackhole 消费写入后的字段值
     */
    @Benchmark
    public void byteBeanSet(Blackhole blackhole) {
        fieldAccessors.set(fieldIndex, entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /**
     * 以完整类名运行该基准，避免与其他基准互相干扰。
     *
     * @param args JMH 运行参数
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvoker100Benchmark.class.getName()});
    }
}
