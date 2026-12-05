package com.github.archtiger.bytebean.benchmarks.core.invoker.method;

import cn.hutool.core.util.ReflectUtil;
import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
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
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 批量 getter / setter 调用性能基准（JMH 用例 PF-002，规模 N = 100）。
 * <p>
 * 对比方式：DIRECT（编译期静态绑定，主基线）、REFLECT（Method.invoke）、HUTOOL（ReflectUtil.invoke）、
 * METHODHANDLE（invokeExact）、BYTEBEAN（MethodAccessors）；VARHANDLE 仅作字段直读参考值，
 * 不参与方法调用方式的比值判定（用例文档已登记该例外）。被测实体为 Field100Entity，遍历其全部
 * getFieldX / setFieldX 方法，规模按测试规范 §4.2 以类名后缀区分。
 * <p>
 * 所有 setter 路径在遍历后统一读回全部字段交给 Blackhole，保证写操作不会被 JIT 消除，
 * 且各路径承担相同的读回开销；用例定义与判定标准见
 * {@code docs/性能基准/MethodInvokerJMH性能基准用例.md}。
 *
 * @author ZIJIDELU
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 2)
@Measurement(iterations = 5, time = 2)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvoker100Benchmark {

    /** 被测实体的字段数，与夹具声明的字段数量一致。 */
    private static final int FIELD_COUNT = 100;

    /** 各对象类型的写入值均为编译期常量，避免基准方法内构造临时对象。 */
    private static final Integer WRITE_VALUE = 100;
    private static final Long WRITE_VALUE_LONG = 100L;
    private static final String WRITE_VALUE_STRING = "100";
    private static final Double WRITE_VALUE_DOUBLE = 100.0;
    private static final Boolean WRITE_VALUE_BOOLEAN = Boolean.TRUE;
    private static final Float WRITE_VALUE_FLOAT = 100.0F;
    private static final Character WRITE_VALUE_CHARACTER = '1';
    private static final Short WRITE_VALUE_SHORT = (short) 100;
    private static final Byte WRITE_VALUE_BYTE = (byte) 100;

    /** 六种方式共用的实体实例。 */
    private Field100Entity entity;

    /** 预热后的 getter / setter MethodHandle 列表。 */
    private List<MethodHandle> getterHandles;
    private List<MethodHandle> setterHandles;

    /** 预热后的反射方法列表，Hutool 路径复用同一批 Method 对象。 */
    private List<Method> reflectGetters;
    private List<Method> reflectSetters;

    /** 字段直读参考基线使用的 VarHandle 列表，同时用于 setter 路径的状态读回。 */
    private List<VarHandle> fieldVarHandles;

    /** ByteBean 方法访问器与全部 getter / setter 的统一索引。 */
    private MethodAccessors methodAccessors;
    private int[] getterIndexes;
    private int[] setterIndexes;

    /** 按字段实际类型预先准备的写入值，避免基准方法内构造临时对象。 */
    private Object[] setterValues;

    /** 预分配的反射参数数组，避免 Method.invoke 每次调用时创建 varargs 数组。 */
    private Object[][] setterArgs;

    /**
     * 一次性准备实体、反射方法、JDK 句柄、VarHandle 与 ByteBean 索引，基准方法内不做准备工作。
     *
     * @throws ReflectiveOperationException 方法或字段解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        entity = new Field100Entity();
        getterHandles = new ArrayList<>(FIELD_COUNT);
        setterHandles = new ArrayList<>(FIELD_COUNT);
        reflectGetters = new ArrayList<>(FIELD_COUNT);
        reflectSetters = new ArrayList<>(FIELD_COUNT);
        fieldVarHandles = new ArrayList<>(FIELD_COUNT);
        getterIndexes = new int[FIELD_COUNT];
        setterIndexes = new int[FIELD_COUNT];
        setterValues = new Object[FIELD_COUNT];
        setterArgs = new Object[FIELD_COUNT][];

        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(Field100Entity.class, lookup);
        methodAccessors = MethodAccessors.of(Field100Entity.class);

        for (int i = 1; i <= FIELD_COUNT; i++) {
            final String fieldName = "field" + i;
            final String capitalizedName = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            final String getterName = "get" + capitalizedName;
            final String setterName = "set" + capitalizedName;

            // 按夹具实际字段类型定位方法：N=1000 的夹具由九种对象类型分段组成，不能统一按 Integer 定位
            final Class<?> fieldType = Field100Entity.class.getDeclaredField(fieldName).getType();
            final Method getter = Field100Entity.class.getMethod(getterName);
            final Method setter = Field100Entity.class.getMethod(setterName, fieldType);
            reflectGetters.add(getter);
            reflectSetters.add(setter);
            // 句柄签名在 Setup 中统一为 Object，invokeExact 调用点无需按字段类型分支；转换成本不计入基准
            getterHandles.add(lookup.unreflect(getter)
                    .asType(MethodType.methodType(Object.class, Field100Entity.class)));
            setterHandles.add(lookup.unreflect(setter)
                    .asType(MethodType.methodType(void.class, Field100Entity.class, Object.class)));
            fieldVarHandles.add(entityLookup.findVarHandle(Field100Entity.class, fieldName, fieldType));
            setterValues[i - 1] = valueForType(fieldType);
            setterArgs[i - 1] = new Object[]{setterValues[i - 1]};

            getterIndexes[i - 1] = methodAccessors.getMethodIndex(getterName);
            setterIndexes[i - 1] = methodAccessors.getMethodIndex(setterName, fieldType);
            // 查询入口只返回 -1；初始化阶段快速失败，避免基准使用无效索引
            if (getterIndexes[i - 1] < 0 || setterIndexes[i - 1] < 0) {
                throw new IllegalStateException("Cannot find getter/setter for field: " + fieldName);
            }
        }
    }

    /**
     * 按字段实际类型返回对应写入值，只在 Setup 中调用一次。
     *
     * @param fieldType 字段声明类型
     * @return 与该类型匹配的预装箱写入值
     */
    private static Object valueForType(Class<?> fieldType) {
        if (fieldType == Integer.class) {
            return WRITE_VALUE;
        }
        if (fieldType == Long.class) {
            return WRITE_VALUE_LONG;
        }
        if (fieldType == String.class) {
            return WRITE_VALUE_STRING;
        }
        if (fieldType == Double.class) {
            return WRITE_VALUE_DOUBLE;
        }
        if (fieldType == Boolean.class) {
            return WRITE_VALUE_BOOLEAN;
        }
        if (fieldType == Float.class) {
            return WRITE_VALUE_FLOAT;
        }
        if (fieldType == Character.class) {
            return WRITE_VALUE_CHARACTER;
        }
        if (fieldType == Short.class) {
            return WRITE_VALUE_SHORT;
        }
        if (fieldType == Byte.class) {
            return WRITE_VALUE_BYTE;
        }
        throw new IllegalStateException("Unsupported field type: " + fieldType);
    }

    /**
     * 读回全部字段状态并交给 Blackhole，防止 setter 路径的写操作被 JIT 消除。
     * 所有 setter 基准共用本方法，读回开销在各路径间保持一致。
     *
     * @param blackhole 消费字段当前值
     */
    private void consumeAllFields(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(fieldVarHandles.get(i).get(entity));
        }
    }

    /**
     * PF-002-01：直接调用全部 getter，主基线。
     *
     * @param blackhole 消费每个 getter 的返回值
     */
    @Benchmark
    public void directGet(Blackhole blackhole) {
        blackhole.consume(entity.getField1());
        blackhole.consume(entity.getField2());
        blackhole.consume(entity.getField3());
        blackhole.consume(entity.getField4());
        blackhole.consume(entity.getField5());
        blackhole.consume(entity.getField6());
        blackhole.consume(entity.getField7());
        blackhole.consume(entity.getField8());
        blackhole.consume(entity.getField9());
        blackhole.consume(entity.getField10());
        blackhole.consume(entity.getField11());
        blackhole.consume(entity.getField12());
        blackhole.consume(entity.getField13());
        blackhole.consume(entity.getField14());
        blackhole.consume(entity.getField15());
        blackhole.consume(entity.getField16());
        blackhole.consume(entity.getField17());
        blackhole.consume(entity.getField18());
        blackhole.consume(entity.getField19());
        blackhole.consume(entity.getField20());
        blackhole.consume(entity.getField21());
        blackhole.consume(entity.getField22());
        blackhole.consume(entity.getField23());
        blackhole.consume(entity.getField24());
        blackhole.consume(entity.getField25());
        blackhole.consume(entity.getField26());
        blackhole.consume(entity.getField27());
        blackhole.consume(entity.getField28());
        blackhole.consume(entity.getField29());
        blackhole.consume(entity.getField30());
        blackhole.consume(entity.getField31());
        blackhole.consume(entity.getField32());
        blackhole.consume(entity.getField33());
        blackhole.consume(entity.getField34());
        blackhole.consume(entity.getField35());
        blackhole.consume(entity.getField36());
        blackhole.consume(entity.getField37());
        blackhole.consume(entity.getField38());
        blackhole.consume(entity.getField39());
        blackhole.consume(entity.getField40());
        blackhole.consume(entity.getField41());
        blackhole.consume(entity.getField42());
        blackhole.consume(entity.getField43());
        blackhole.consume(entity.getField44());
        blackhole.consume(entity.getField45());
        blackhole.consume(entity.getField46());
        blackhole.consume(entity.getField47());
        blackhole.consume(entity.getField48());
        blackhole.consume(entity.getField49());
        blackhole.consume(entity.getField50());
        blackhole.consume(entity.getField51());
        blackhole.consume(entity.getField52());
        blackhole.consume(entity.getField53());
        blackhole.consume(entity.getField54());
        blackhole.consume(entity.getField55());
        blackhole.consume(entity.getField56());
        blackhole.consume(entity.getField57());
        blackhole.consume(entity.getField58());
        blackhole.consume(entity.getField59());
        blackhole.consume(entity.getField60());
        blackhole.consume(entity.getField61());
        blackhole.consume(entity.getField62());
        blackhole.consume(entity.getField63());
        blackhole.consume(entity.getField64());
        blackhole.consume(entity.getField65());
        blackhole.consume(entity.getField66());
        blackhole.consume(entity.getField67());
        blackhole.consume(entity.getField68());
        blackhole.consume(entity.getField69());
        blackhole.consume(entity.getField70());
        blackhole.consume(entity.getField71());
        blackhole.consume(entity.getField72());
        blackhole.consume(entity.getField73());
        blackhole.consume(entity.getField74());
        blackhole.consume(entity.getField75());
        blackhole.consume(entity.getField76());
        blackhole.consume(entity.getField77());
        blackhole.consume(entity.getField78());
        blackhole.consume(entity.getField79());
        blackhole.consume(entity.getField80());
        blackhole.consume(entity.getField81());
        blackhole.consume(entity.getField82());
        blackhole.consume(entity.getField83());
        blackhole.consume(entity.getField84());
        blackhole.consume(entity.getField85());
        blackhole.consume(entity.getField86());
        blackhole.consume(entity.getField87());
        blackhole.consume(entity.getField88());
        blackhole.consume(entity.getField89());
        blackhole.consume(entity.getField90());
        blackhole.consume(entity.getField91());
        blackhole.consume(entity.getField92());
        blackhole.consume(entity.getField93());
        blackhole.consume(entity.getField94());
        blackhole.consume(entity.getField95());
        blackhole.consume(entity.getField96());
        blackhole.consume(entity.getField97());
        blackhole.consume(entity.getField98());
        blackhole.consume(entity.getField99());
        blackhole.consume(entity.getField100());
    }

    /**
     * PF-002-01：直接调用全部 setter，随后读回全部字段状态。
     *
     * @param blackhole 消费读回的字段值
     */
    @Benchmark
    public void directSet(Blackhole blackhole) {
        entity.setField1(WRITE_VALUE);
        entity.setField2(WRITE_VALUE);
        entity.setField3(WRITE_VALUE);
        entity.setField4(WRITE_VALUE);
        entity.setField5(WRITE_VALUE);
        entity.setField6(WRITE_VALUE);
        entity.setField7(WRITE_VALUE);
        entity.setField8(WRITE_VALUE);
        entity.setField9(WRITE_VALUE);
        entity.setField10(WRITE_VALUE);
        entity.setField11(WRITE_VALUE);
        entity.setField12(WRITE_VALUE);
        entity.setField13(WRITE_VALUE);
        entity.setField14(WRITE_VALUE);
        entity.setField15(WRITE_VALUE);
        entity.setField16(WRITE_VALUE);
        entity.setField17(WRITE_VALUE);
        entity.setField18(WRITE_VALUE);
        entity.setField19(WRITE_VALUE);
        entity.setField20(WRITE_VALUE);
        entity.setField21(WRITE_VALUE);
        entity.setField22(WRITE_VALUE);
        entity.setField23(WRITE_VALUE);
        entity.setField24(WRITE_VALUE);
        entity.setField25(WRITE_VALUE);
        entity.setField26(WRITE_VALUE);
        entity.setField27(WRITE_VALUE);
        entity.setField28(WRITE_VALUE);
        entity.setField29(WRITE_VALUE);
        entity.setField30(WRITE_VALUE);
        entity.setField31(WRITE_VALUE);
        entity.setField32(WRITE_VALUE);
        entity.setField33(WRITE_VALUE);
        entity.setField34(WRITE_VALUE);
        entity.setField35(WRITE_VALUE);
        entity.setField36(WRITE_VALUE);
        entity.setField37(WRITE_VALUE);
        entity.setField38(WRITE_VALUE);
        entity.setField39(WRITE_VALUE);
        entity.setField40(WRITE_VALUE);
        entity.setField41(WRITE_VALUE);
        entity.setField42(WRITE_VALUE);
        entity.setField43(WRITE_VALUE);
        entity.setField44(WRITE_VALUE);
        entity.setField45(WRITE_VALUE);
        entity.setField46(WRITE_VALUE);
        entity.setField47(WRITE_VALUE);
        entity.setField48(WRITE_VALUE);
        entity.setField49(WRITE_VALUE);
        entity.setField50(WRITE_VALUE);
        entity.setField51(WRITE_VALUE);
        entity.setField52(WRITE_VALUE);
        entity.setField53(WRITE_VALUE);
        entity.setField54(WRITE_VALUE);
        entity.setField55(WRITE_VALUE);
        entity.setField56(WRITE_VALUE);
        entity.setField57(WRITE_VALUE);
        entity.setField58(WRITE_VALUE);
        entity.setField59(WRITE_VALUE);
        entity.setField60(WRITE_VALUE);
        entity.setField61(WRITE_VALUE);
        entity.setField62(WRITE_VALUE);
        entity.setField63(WRITE_VALUE);
        entity.setField64(WRITE_VALUE);
        entity.setField65(WRITE_VALUE);
        entity.setField66(WRITE_VALUE);
        entity.setField67(WRITE_VALUE);
        entity.setField68(WRITE_VALUE);
        entity.setField69(WRITE_VALUE);
        entity.setField70(WRITE_VALUE);
        entity.setField71(WRITE_VALUE);
        entity.setField72(WRITE_VALUE);
        entity.setField73(WRITE_VALUE);
        entity.setField74(WRITE_VALUE);
        entity.setField75(WRITE_VALUE);
        entity.setField76(WRITE_VALUE);
        entity.setField77(WRITE_VALUE);
        entity.setField78(WRITE_VALUE);
        entity.setField79(WRITE_VALUE);
        entity.setField80(WRITE_VALUE);
        entity.setField81(WRITE_VALUE);
        entity.setField82(WRITE_VALUE);
        entity.setField83(WRITE_VALUE);
        entity.setField84(WRITE_VALUE);
        entity.setField85(WRITE_VALUE);
        entity.setField86(WRITE_VALUE);
        entity.setField87(WRITE_VALUE);
        entity.setField88(WRITE_VALUE);
        entity.setField89(WRITE_VALUE);
        entity.setField90(WRITE_VALUE);
        entity.setField91(WRITE_VALUE);
        entity.setField92(WRITE_VALUE);
        entity.setField93(WRITE_VALUE);
        entity.setField94(WRITE_VALUE);
        entity.setField95(WRITE_VALUE);
        entity.setField96(WRITE_VALUE);
        entity.setField97(WRITE_VALUE);
        entity.setField98(WRITE_VALUE);
        entity.setField99(WRITE_VALUE);
        entity.setField100(WRITE_VALUE);
        consumeAllFields(blackhole);
    }

    /**
     * PF-002-02：传统反射遍历全部 getter。
     *
     * @param blackhole 消费每个 getter 的返回值
     * @throws ReflectiveOperationException 反射调用失败时抛出
     */
    @Benchmark
    public void reflectGet(Blackhole blackhole) throws ReflectiveOperationException {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(reflectGetters.get(i).invoke(entity));
        }
    }

    /**
     * PF-002-02：传统反射遍历全部 setter。
     *
     * @param blackhole 消费读回的字段值
     * @throws ReflectiveOperationException 反射调用失败时抛出
     */
    @Benchmark
    public void reflectSet(Blackhole blackhole) throws ReflectiveOperationException {
        for (int i = 0; i < FIELD_COUNT; i++) {
            reflectSetters.get(i).invoke(entity, setterArgs[i]);
        }
        consumeAllFields(blackhole);
    }

    /**
     * PF-002-03：Hutool ReflectUtil 遍历全部 getter。
     *
     * @param blackhole 消费每个 getter 的返回值
     */
    @Benchmark
    public void hutoolGet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(ReflectUtil.invoke(entity, reflectGetters.get(i)));
        }
    }

    /**
     * PF-002-03：Hutool ReflectUtil 遍历全部 setter。
     *
     * @param blackhole 消费读回的字段值
     */
    @Benchmark
    public void hutoolSet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            ReflectUtil.invoke(entity, reflectSetters.get(i), setterArgs[i]);
        }
        consumeAllFields(blackhole);
    }

    /**
     * PF-002-04：MethodHandle 用 invokeExact 遍历全部 getter，调用点返回类型与句柄精确匹配。
     *
     * @param blackhole 消费每个 getter 的返回值
     * @throws Throwable 句柄调用失败时抛出
     */
    @Benchmark
    public void methodHandleGet(Blackhole blackhole) throws Throwable {
        for (int i = 0; i < FIELD_COUNT; i++) {
            Object value = getterHandles.get(i).invokeExact(entity);
            blackhole.consume(value);
        }
    }

    /**
     * PF-002-04：MethodHandle 用 invokeExact 遍历全部 setter。
     *
     * @param blackhole 消费读回的字段值
     * @throws Throwable 句柄调用失败时抛出
     */
    @Benchmark
    public void methodHandleSet(Blackhole blackhole) throws Throwable {
        for (int i = 0; i < FIELD_COUNT; i++) {
            setterHandles.get(i).invokeExact(entity, setterValues[i]);
        }
        consumeAllFields(blackhole);
    }

    /**
     * PF-002-05：ByteBean MethodAccessors 按索引遍历全部 getter。
     *
     * @param blackhole 消费每个 getter 的返回值
     */
    @Benchmark
    public void byteBeanGet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(methodAccessors.invoke(getterIndexes[i], entity));
        }
    }

    /**
     * PF-002-05：ByteBean MethodAccessors 按索引遍历全部 setter。
     *
     * @param blackhole 消费读回的字段值
     */
    @Benchmark
    public void byteBeanSet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            methodAccessors.invoke1(setterIndexes[i], entity, setterValues[i]);
        }
        consumeAllFields(blackhole);
    }

    /**
     * PF-002-06：VarHandle 字段直读参考值，不参与方法调用方式的比值判定。
     *
     * @param blackhole 消费每个字段值
     */
    @Benchmark
    public void varHandleGet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(fieldVarHandles.get(i).get(entity));
        }
    }

    /**
     * PF-002-06：VarHandle 字段直写参考值，不参与方法调用方式的比值判定。
     *
     * @param blackhole 消费读回的字段值
     */
    @Benchmark
    public void varHandleSet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            fieldVarHandles.get(i).set(entity, setterValues[i]);
        }
        consumeAllFields(blackhole);
    }

    /**
     * 以完整类名运行该基准，避免与其他基准互相干扰。
     *
     * @param args JMH 运行参数
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker100Benchmark.class.getName()});
    }
}
