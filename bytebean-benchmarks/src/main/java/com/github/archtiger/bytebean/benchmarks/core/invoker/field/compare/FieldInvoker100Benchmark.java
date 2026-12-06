package com.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import cn.hutool.core.util.ReflectUtil;
import com.github.archtiger.bytebean.core.FieldAccessors;
import com.github.archtiger.bytebean.benchmarks.core.fixtures.BenchmarkEntityFactory;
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
import java.lang.reflect.Field;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 单字段读 / 写性能基准（JMH 用例 PF-001，规模 N = 100）。
 * <p>
 * 六种访问方式横向对比：DIRECT（直接调用 getter / setter，主基线）、REFLECT（传统反射）、
 * HUTOOL（ReflectUtil）、VARHANDLE（JDK 原生 VarHandle）、METHODHANDLE（invokeExact）、
 * BYTEBEAN（FieldAccessors）。被测字段固定为 {@code field5}，所有路径共用同一实体与同一写入值。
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

    /** 六种方式共同读写的字段名。 */
    private static final String FIELD_NAME = "field5";

    /** 预先装箱的写入值，避免基准方法内构造临时对象。 */
    private static final Integer WRITE_VALUE = 999;

    /** 六种方式共用的实体实例。 */
    private Object entity;

    /** 绑定动态实体 getter 的直调句柄，作为不经过反射的读取基线。 */
    private BenchmarkEntityFactory.DirectGetter directGetter;

    /** 绑定动态实体 setter 的直调句柄，作为不经过反射的写入基线。 */
    private BenchmarkEntityFactory.DirectSetter directSetter;

    /** 预热后的反射字段对象。 */
    private Field reflectField;

    /** JDK 原生 VarHandle，由 privateLookupIn 取得实体 nest 权限后创建。 */
    private VarHandle varHandle;

    /** field5 的 getter / setter 句柄，调用点使用 invokeExact 精确匹配。 */
    private MethodHandle getterHandle;
    private MethodHandle setterHandle;

    /** 预分配的反射参数数组，避免 Method.invoke 每次调用时创建 varargs 数组。 */
    private Object[] setterArgs;

    /** ByteBean 字段访问器与 field5 的统一索引。 */
    private FieldAccessors fieldAccessors;
    private int fieldIndex;

    /**
     * 一次性生成实体并准备反射字段、JDK 句柄与 ByteBean 索引，基准方法内不做准备工作。
     *
     * @throws ReflectiveOperationException 字段或方法解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        // 被测实体按规模动态生成；所有访问路径共用同一个 Class 与实例
        final Class<?> entityClass = BenchmarkEntityFactory.fieldEntityClass(100);
        entity = entityClass.getDeclaredConstructor().newInstance();
        directGetter = BenchmarkEntityFactory.directGetter(entityClass, "getField5", Integer.class);
        directSetter = BenchmarkEntityFactory.directSetter(entityClass, "setField5", Integer.class);

        reflectField = entityClass.getDeclaredField(FIELD_NAME);
        reflectField.setAccessible(true);

        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        varHandle = entityLookup
                .findVarHandle(entityClass, FIELD_NAME, Integer.class);
        // 句柄接收者适配为 Object，与基准 state 中保存的实体类型解耦
        getterHandle = entityLookup.findVirtual(entityClass, "getField5",
                MethodType.methodType(Integer.class))
                .asType(MethodType.methodType(Integer.class, Object.class));
        setterHandle = entityLookup.findVirtual(entityClass, "setField5",
                MethodType.methodType(void.class, Integer.class))
                .asType(MethodType.methodType(void.class, Object.class, Integer.class));
        setterArgs = new Object[]{WRITE_VALUE};

        fieldAccessors = Objects.requireNonNull(FieldAccessors.of(entityClass)).value();
        fieldIndex = fieldAccessors.getFieldGetterIndex(FIELD_NAME);
        // 查询入口只返回 -1；初始化阶段快速失败，避免基准使用无效索引
        if (fieldIndex < 0) {
            throw new IllegalStateException("Cannot find field: " + FIELD_NAME);
        }
    }

    /**
     * PF-001-01：直接调用 getter，主基线。
     *
     * @return 字段当前值
     */
    @Benchmark
    public Object directGet() {
        return directGetter.get(entity);
    }

    /**
     * PF-001-02：直接调用 setter，随后消费状态字段防止写操作被消除。
     *
     * @param blackhole 消费写入后的字段值
     */
    @Benchmark
    public void directSet(Blackhole blackhole) {
        directSetter.set(entity, WRITE_VALUE);
        blackhole.consume(directGetter.get(entity));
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
        blackhole.consume(directGetter.get(entity));
    }

    /**
     * PF-001-04：Hutool 按字段名读。
     *
     * @return 字段当前值
     */
    @Benchmark
    public Object hutoolGet() {
        return ReflectUtil.getFieldValue(entity, FIELD_NAME);
    }

    /**
     * PF-001-04：Hutool 按字段名写。
     *
     * @param blackhole 消费写入后的字段值
     */
    @Benchmark
    public void hutoolSet(Blackhole blackhole) {
        ReflectUtil.setFieldValue(entity, FIELD_NAME, WRITE_VALUE);
        blackhole.consume(directGetter.get(entity));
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
        blackhole.consume(directGetter.get(entity));
    }

    /**
     * PF-001-06：MethodHandle 用 invokeExact 调用 getter，调用点返回类型与句柄精确匹配。
     *
     * @return 字段当前值
     * @throws Throwable 句柄调用失败时抛出
     */
    @Benchmark
    public Object methodHandleGet() throws Throwable {
        return (Integer) getterHandle.invokeExact(entity);
    }

    /**
     * PF-001-06：MethodHandle 用 invokeExact 调用 setter。
     *
     * @param blackhole 消费写入后的字段值
     * @throws Throwable 句柄调用失败时抛出
     */
    @Benchmark
    public void methodHandleSet(Blackhole blackhole) throws Throwable {
        setterHandle.invokeExact(entity, WRITE_VALUE);
        blackhole.consume(directGetter.get(entity));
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
        blackhole.consume(directGetter.get(entity));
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
