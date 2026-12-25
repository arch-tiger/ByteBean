package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import com.esotericsoftware.reflectasm.FieldAccess;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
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
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

/**
 * 单字段读 / 写性能基准（JMH 用例 PF-001，规模 N = 100）。
 * <p>
 * 五种访问方式横向对比：DIRECT（直接调用 getter / setter，主基线）、REFLECT（传统反射）、
 * VARHANDLE（JDK 原生 VarHandle）、REFLECTASM（ReflectASM FieldAccess）、BYTEBEAN（FieldAccessors）。
 * 字段 {@code field5} 为 Integer（引用类型），字段 {@code primitiveField5} 为 int（基本类型），
 * 两套平行基准分别覆盖通用与 ByteBean 特化路径。
 * <p>
 * 写入路径采用「统一 VarHandle 回读」防死代码消除：每条 set 方法写完字段后都用同一组
 * static final {@link VarHandleHolder} 回读，使各写入机制承担同一份观测成本；directSet 与
 * byteBeanSet 的绝对值包含回读成本，写机制差异应通过同族 set 差值判断。
 * VarHandle 基准走 static final 持有类，拿回 JIT 编译期常量快路径。
 * <p>
 * 规模按 Bean 场景统一区间选取（10 / 100 / 200 / 250），与构造器参数数、方法数（2N）共用同一字段数 N，便于三域横向对照。原 450 / 1000 超出 JVM 254 参数槽上限，不再进入横向对照，由阈值回归校准（PF-019）覆盖。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldInvoker100Benchmark {

    // ===================== Integer 字段常量 =====================

    /** 五种方式共同读写的 Integer 字段名。 */
    private static final String FIELD_NAME = "field5";

    /** 预先装箱的 Integer 写入值，避免基准方法内构造临时对象。 */
    private static final Integer WRITE_VALUE = 999;

    /** Integer 字段初始真实值，避免读基准全程读 null 被常量折叠。 */
    private static final Integer INIT_VALUE = 42;

    // ===================== int 字段常量 =====================

    /** 五种方式共同读写的 int 字段名（基本类型，用于触发 ByteBean 特化路径）。 */
    private static final String PRIMITIVE_FIELD_NAME = "primitiveField5";

    /** int 写入值，直接用字面量避免装箱开销。 */
    private static final int PRIMITIVE_WRITE_VALUE = 999;

    /** int 字段初始真实值。 */
    private static final int PRIMITIVE_INIT_VALUE = 42;

    // ===================== VarHandle 静态持有 =====================
    // VarHandle 走 static final 让 JIT 视为编译期常量，拿回签名多态快路径；
    // 非 final 的 @State 实例字段只能走慢路径，VarHandle 永远垫底。

    /**
     * JDK VarHandle 静态持有类，同时承载 Integer 与 int 两种字段的句柄。
     * <p>
     * static 初始化块在类首次加载时执行一次，失败抛 {@link ExceptionInInitializerError}。
     * 内部方法签名与被测字段类型严格绑定，避免调用端类型不匹配。
     */
    static final class VarHandleHolder {
        /** Integer 字段 field5 的 VarHandle。 */
        static final java.lang.invoke.VarHandle VH_INTEGER;
        /** int 字段 primitiveField5 的 VarHandle。 */
        static final java.lang.invoke.VarHandle VH_INT;

        static {
            try {
                final MethodHandles.Lookup lookup =
                        MethodHandles.privateLookupIn(Field100Entity.class, MethodHandles.lookup());
                VH_INTEGER = lookup.findVarHandle(Field100Entity.class, FIELD_NAME, Integer.class);
                VH_INT = lookup.findVarHandle(Field100Entity.class, PRIMITIVE_FIELD_NAME, int.class);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        /** 读取 Integer 字段 field5。 */
        static Object getInteger(Field100Entity e) {
            return VH_INTEGER.get(e);
        }

        /** 写入 Integer 字段 field5。 */
        static void setInteger(Field100Entity e, Object v) {
            VH_INTEGER.set(e, v);
        }

        /** 读取 int 字段 primitiveField5，直接返回基本类型不装箱。 */
        static int getInt(Field100Entity e) {
            return (int) VH_INT.get(e);
        }

        /** 写入 int 字段 primitiveField5。 */
        static void setInt(Field100Entity e, int v) {
            VH_INT.set(e, v);
        }
    }

    // ===================== Integer 字段实例状态 =====================

    /** 基准共用的实体实例，Integer 字段初始化为 INIT_VALUE。 */
    private Field100Entity entity;

    /** 预热后的 Integer 反射字段对象。 */
    private Field reflectFieldInteger;

    /** ReflectASM 对 Integer 字段的访问器与索引。 */
    private FieldAccess reflectasmFieldAccess;
    private int reflectasmFieldIndexInteger;

    /** ByteBean 对 Integer 字段的访问器与统一索引。 */
    private FieldAccessors fieldAccessors;
    private int fieldIndexInteger;
    private int setterIndexInteger;

    // ===================== int 字段实例状态 =====================

    /** 预热后的 int 反射字段对象。 */
    private Field reflectFieldInt;

    /** ReflectASM 对 int 字段的索引（复用 reflectasmFieldAccess 实例）。 */
    private int reflectasmFieldIndexInt;

    /** ByteBean 对 int 字段的统一索引（复用 fieldAccessors 实例）。 */
    private int fieldIndexInt;
    private int setterIndexInt;
    private FieldInvoker rawFieldInvoker;
    private int rawFieldIndexInteger;
    private int rawSetterIndexInteger;
    private int rawFieldIndexInt;
    private int rawSetterIndexInt;
    private FieldVarHandleInvoker varHandleInvoker;

    // ===================== Setup =====================

    /**
     * 一次性准备实体并解析反射字段、ReflectASM 索引与 ByteBean 索引。
     * VarHandle 由 {@link VarHandleHolder} 静态初始化块在类加载时创建，这里不再处理。
     *
     * @throws ReflectiveOperationException 字段解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        final Class<?> entityClass = Field100Entity.class;

        entity = new Field100Entity();
        // 读基准消费真实字段状态，避免全 null / 全零被常量折叠；与写入值不同便于区分读/写态
        entity.field5 = INIT_VALUE;
        entity.primitiveField5 = PRIMITIVE_INIT_VALUE;

        // Integer 反射字段
        reflectFieldInteger = entityClass.getDeclaredField(FIELD_NAME);
        reflectFieldInteger.setAccessible(true);
        // int 反射字段
        reflectFieldInt = entityClass.getDeclaredField(PRIMITIVE_FIELD_NAME);
        reflectFieldInt.setAccessible(true);

        // ReflectASM：同一个 FieldAccess 实例承载 public 字段
        reflectasmFieldAccess = FieldAccess.get(entityClass);
        reflectasmFieldIndexInteger = reflectasmFieldAccess.getIndex(FIELD_NAME);
        reflectasmFieldIndexInt = reflectasmFieldAccess.getIndex(PRIMITIVE_FIELD_NAME);
        if (reflectasmFieldIndexInteger < 0 || reflectasmFieldIndexInt < 0) {
            throw new IllegalStateException("Cannot find field by ReflectASM: "
                    + FIELD_NAME + " / " + PRIMITIVE_FIELD_NAME);
        }

        // ByteBean 统一索引
        fieldAccessors = FieldAccessors.of(entityClass).orElseThrow();
        fieldIndexInteger = fieldAccessors.getterIndexOfName(FIELD_NAME);
        setterIndexInteger = fieldAccessors.setterIndexOfNameAndType(FIELD_NAME, Integer.class);
        fieldIndexInt = fieldAccessors.getterIndexOfNameAndType(PRIMITIVE_FIELD_NAME, int.class);
        setterIndexInt = fieldAccessors.setterIndexOfNameAndType(PRIMITIVE_FIELD_NAME, int.class);
        // 基础 invoker 直调：与聚合层同一缓存单例，当前类局部索引 == 统一索引（seg=0）
        rawFieldInvoker = FieldByteCodeInvoker.of(entityClass).orElseThrow();
        rawFieldIndexInteger = fieldIndexInteger;
        rawSetterIndexInteger = setterIndexInteger;
        rawFieldIndexInt = fieldIndexInt;
        rawSetterIndexInt = setterIndexInt;

        // VarHandle 回退 invoker：同索引对比完整回退路径（checkIndex + 数组寻址）
        varHandleInvoker = FieldVarHandleInvoker.of(entityClass).orElseThrow();

        if (fieldIndexInteger < 0 || setterIndexInteger < 0 || fieldIndexInt < 0 || setterIndexInt < 0) {
            throw new IllegalStateException("Cannot find field: "
                    + FIELD_NAME + "(idx=" + fieldIndexInteger + ") / "
                    + PRIMITIVE_FIELD_NAME + "(idx=" + fieldIndexInt + ")");
        }
    }

    // ============================================================================
    // Integer 字段读写（PF-001-01 ~ PF-001-07）
    // ============================================================================

    /**
     * PF-001-01：直接调用 getter，主基线。
     *
     * @return 字段当前值
     */
    @Benchmark
    public void directGet(Blackhole blackhole) {
        blackhole.consume(entity.getField5());
    }

    /**
     * PF-001-02：直接调用 setter，统一 VarHandle 回读防死代码消除。
     *
     * @return 写入后的字段值
     */
    @Benchmark
    public void directSet(Blackhole blackhole) {
        entity.setField5(WRITE_VALUE);
        blackhole.consume(VarHandleHolder.getInteger(entity));
    }

    /**
     * PF-001-03：传统反射读。
     *
     * @return 字段当前值
     * @throws IllegalAccessException 反射读取失败时抛出
     */
    @Benchmark
    public void reflectGet(Blackhole blackhole) throws IllegalAccessException {
        blackhole.consume(reflectFieldInteger.get(entity));
    }

    /**
     * PF-001-03：传统反射写，统一 VarHandle 回读。
     *
     * @return 写入后的字段值
     * @throws IllegalAccessException 反射写入失败时抛出
     */
    @Benchmark
    public void reflectSet(Blackhole blackhole) throws IllegalAccessException {
        reflectFieldInteger.set(entity, WRITE_VALUE);
        blackhole.consume(VarHandleHolder.getInteger(entity));
    }

    /**
     * PF-001-05：JDK 原生 VarHandle 读（static final 持有类快路径）。
     *
     * @return 字段当前值
     */
    @Benchmark
    public void varHandleGet(Blackhole blackhole) {
        blackhole.consume(VarHandleHolder.getInteger(entity));
    }

    /**
     * PF-001-05：JDK 原生 VarHandle 写，同一个句柄回读。
     *
     * @return 写入后的字段值
     */
    @Benchmark
    public void varHandleSet(Blackhole blackhole) {
        VarHandleHolder.setInteger(entity, WRITE_VALUE);
        blackhole.consume(VarHandleHolder.getInteger(entity));
    }

    /**
     * PF-001-04：ReflectASM FieldAccess 按索引读。
     *
     * @return 字段当前值
     */
    @Benchmark
    public void reflectasmGet(Blackhole blackhole) {
        blackhole.consume(reflectasmFieldAccess.get(entity, reflectasmFieldIndexInteger));
    }

    /**
     * PF-001-04：ReflectASM FieldAccess 按索引写，统一 VarHandle 回读。
     *
     * @return 写入后的字段值
     */
    @Benchmark
    public void reflectasmSet(Blackhole blackhole) {
        reflectasmFieldAccess.set(entity, reflectasmFieldIndexInteger, WRITE_VALUE);
        blackhole.consume(VarHandleHolder.getInteger(entity));
    }

    /**
     * PF-001-07：ByteBean FieldAccessors 按索引读（引用类型通用路径）。
     *
     * @return 字段当前值
     */
    @Benchmark
    public void byteBeanGet(Blackhole blackhole) {
        blackhole.consume(fieldAccessors.get(fieldIndexInteger, entity));
    }

    /**
     * PF-001-07：ByteBean FieldAccessors 按索引写，统一 VarHandle 回读。
     *
     * @return 写入后的字段值
     */
    @Benchmark
    public void byteBeanSet(Blackhole blackhole) {
        fieldAccessors.set(setterIndexInteger, entity, WRITE_VALUE);
        blackhole.consume(VarHandleHolder.getInteger(entity));
    }

    // ============================================================================
    // int 字段读写（PF-001-09 ~ PF-001-12，基本类型特化路径）
    // ============================================================================

    /**
     * PF-001-09：int 字段直接读，主基线（对比 directGet，观察装箱差异）。
     *
     * @return 字段当前值，int 自动装箱为 Object
     */
    @Benchmark
    public void directPrimitiveGet(Blackhole blackhole) {
        blackhole.consume(entity.getPrimitiveField5());
    }

    /**
     * PF-001-09：int 字段直接写，统一 VarHandle 回读。
     *
     * @return 写入后的字段值，自动装箱为 Object
     */
    @Benchmark
    public void directPrimitiveSet(Blackhole blackhole) {
        entity.setPrimitiveField5(PRIMITIVE_WRITE_VALUE);
        blackhole.consume(VarHandleHolder.getInt(entity));
    }

    /**
     * PF-001-10：int 字段传统反射读（Field.get 对 int 自动装箱，如实记录）。
     *
     * @return 字段当前值
     * @throws IllegalAccessException 反射读取失败时抛出
     */
    @Benchmark
    public void reflectPrimitiveGet(Blackhole blackhole) throws IllegalAccessException {
        blackhole.consume(reflectFieldInt.get(entity));
    }

    /**
     * PF-001-10：int 字段传统反射写，统一 VarHandle 回读。
     *
     * @return 写入后的字段值
     * @throws IllegalAccessException 反射写入失败时抛出
     */
    @Benchmark
    public void reflectPrimitiveSet(Blackhole blackhole) throws IllegalAccessException {
        reflectFieldInt.set(entity, PRIMITIVE_WRITE_VALUE);
        blackhole.consume(VarHandleHolder.getInt(entity));
    }

    /**
     * PF-001-11：int 字段 VarHandle 读（static final 持有类，不装箱）。
     *
     * @return 字段当前值，int 返回
     */
    @Benchmark
    public void varHandlePrimitiveGet(Blackhole blackhole) {
        blackhole.consume(VarHandleHolder.getInt(entity));
    }

    /**
     * PF-001-11：int 字段 VarHandle 写，同一个句柄回读。
     *
     * @return 写入后的字段值
     */
    @Benchmark
    public void varHandlePrimitiveSet(Blackhole blackhole) {
        VarHandleHolder.setInt(entity, PRIMITIVE_WRITE_VALUE);
        blackhole.consume(VarHandleHolder.getInt(entity));
    }

    /**
     * PF-001-12：int 字段 ByteBean 特化读（getInt，省一次装箱）。
     *
     * @return 字段当前值，int 返回（通过返回值装箱为 Object）
     */
    @Benchmark
    public void byteBeanPrimitiveGet(Blackhole blackhole) {
        blackhole.consume(fieldAccessors.getInt(fieldIndexInt, entity));
    }

    /**
     * PF-001-12：int 字段 ByteBean 特化写（setInt），统一 VarHandle 回读。
     *
     * @return 写入后的字段值
     */
    @Benchmark
    public void byteBeanPrimitiveSet(Blackhole blackhole) {
        fieldAccessors.setInt(setterIndexInt, entity, PRIMITIVE_WRITE_VALUE);
        blackhole.consume(VarHandleHolder.getInt(entity));
    }

    /**
     * 以完整类名运行该基准，避免与其他基准互相干扰。
     *
     * @param args JMH 运行参数
     * @throws Exception JMH 启动失败时抛出
     */
    /** PF-001-13：ByteBean 基础 invoker 直调读（无聚合路由）。 */
    @Benchmark
    public void byteBeanRawGet(Blackhole blackhole) {
        blackhole.consume(rawFieldInvoker.get(rawFieldIndexInteger, entity));
    }

    /** PF-001-13：ByteBean 基础 invoker 直调写后统一 VarHandle 回读。 */
    @Benchmark
    public void byteBeanRawSet(Blackhole blackhole) {
        rawFieldInvoker.set(rawSetterIndexInteger, entity, WRITE_VALUE);
        blackhole.consume(VarHandleHolder.VH_INTEGER.get(entity));
    }

    /** PF-001-14：ByteBean 基础 invoker 直调 int 特化读。 */
    @Benchmark
    public void byteBeanRawPrimitiveGet(Blackhole blackhole) {
        blackhole.consume(rawFieldInvoker.getInt(rawFieldIndexInt, entity));
    }

    /** PF-001-14：ByteBean 基础 invoker 直调 int 特化写后统一 VarHandle 回读。 */
    @Benchmark
    public void byteBeanRawPrimitiveSet(Blackhole blackhole) {
        rawFieldInvoker.setInt(rawSetterIndexInt, entity, PRIMITIVE_WRITE_VALUE);
        blackhole.consume(VarHandleHolder.VH_INT.get(entity));
    }

    /** PF-001-15：VarHandle 回退 invoker 按索引读（完整路径：checkIndex + 数组寻址 + VarHandle.get）。 */
    @Benchmark
    public void varHandleFallbackGet(Blackhole blackhole) {
        blackhole.consume(varHandleInvoker.get(rawFieldIndexInteger, entity));
    }

    /** PF-001-15：VarHandle 回退 invoker 按索引写后统一 VarHandle 回读。 */
    @Benchmark
    public void varHandleFallbackSet(Blackhole blackhole) {
        varHandleInvoker.set(rawSetterIndexInteger, entity, WRITE_VALUE);
        blackhole.consume(VarHandleHolder.VH_INTEGER.get(entity));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvoker100Benchmark.class.getName()});
    }
}
