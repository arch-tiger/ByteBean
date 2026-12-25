package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import com.esotericsoftware.reflectasm.MethodAccess;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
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
 * 对比方式：DIRECT（编译期静态绑定，主基线）、REFLECT（Method.invoke）、
 * METHODHANDLE（invokeExact）、REFLECTASM（MethodAccess）、BYTEBEAN（MethodAccessors）。被测实体为 benchmarks 自维护的手写夹具，遍历其全部
 * getFieldX / setFieldX 方法，规模按 Bean 场景统一区间选取（10 / 100 / 200 / 250），与字段域、构造器域共用字段数 N。
 * <p>
 * 所有 setter 路径在遍历后统一读回全部字段交给 Blackhole，保证写操作不会被 JIT 消除，
 * 且各路径承担相同的读回开销；用例定义与判定标准见
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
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

    /** 五种方式共用的实体实例。 */
    private Field100Entity entity;

    /** 预热后的 getter / setter MethodHandle 列表。 */
    private List<MethodHandle> getterHandles;
    private List<MethodHandle> setterHandles;

    /** 预热后的反射方法列表。 */
    private List<Method> reflectGetters;
    private List<Method> reflectSetters;

    /** setter 路径状态读回使用的 VarHandle 列表，保证所有路径消费同一份状态。 */
    private List<VarHandle> fieldVarHandles;

    /** ReflectASM 方法访问器与全部 getter / setter 的索引。 */
    private MethodAccess reflectasmMethodAccess;
    private int[] reflectasmGetterIndexes;
    private int[] reflectasmSetterIndexes;
    /** 预分配的空参数数组，getter 调用避免 varargs 每次分配。 */
    private static final Object[] NO_ARGS = new Object[0];

    /** ByteBean 方法访问器与全部 getter / setter 的统一索引。 */
    private MethodAccessors methodAccessors;
    private int[] getterIndexes;
    private int[] setterIndexes;

    /** ByteBean 基础 invoker 直调：与聚合层同一缓存单例。 */
    private MethodInvoker rawMethodInvoker;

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
        // 反射、句柄与 ByteBean 索引均绑定到手写实体的同一个 Class
        final Class<?> entityClass = Field100Entity.class;
        entity = new Field100Entity();
        getterHandles = new ArrayList<>(FIELD_COUNT);
        setterHandles = new ArrayList<>(FIELD_COUNT);
        reflectGetters = new ArrayList<>(FIELD_COUNT);
        reflectSetters = new ArrayList<>(FIELD_COUNT);
        fieldVarHandles = new ArrayList<>(FIELD_COUNT);
        getterIndexes = new int[FIELD_COUNT];
        setterIndexes = new int[FIELD_COUNT];
        reflectasmGetterIndexes = new int[FIELD_COUNT];
        reflectasmSetterIndexes = new int[FIELD_COUNT];
        setterValues = new Object[FIELD_COUNT];
        setterArgs = new Object[FIELD_COUNT][];

        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        reflectasmMethodAccess = MethodAccess.get(entityClass);
        methodAccessors = MethodAccessors.of(entityClass).orElseThrow();
        rawMethodInvoker = MethodByteCodeInvoker.of(entityClass).orElseThrow();

        for (int i = 1; i <= FIELD_COUNT; i++) {
            final String fieldName = "field" + i;
            final String capitalizedName = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            final String getterName = "get" + capitalizedName;
            final String setterName = "set" + capitalizedName;

            final Class<?> fieldType = entityClass.getDeclaredField(fieldName).getType();
            final Method getter = entityClass.getMethod(getterName);
            final Method setter = entityClass.getMethod(setterName, fieldType);
            reflectGetters.add(getter);
            reflectSetters.add(setter);
            // 接收者必须绑定实体具体类型，与调用点 entity 的静态类型精确匹配；入/出参统一为 Object，调用点无需按字段类型分支
            getterHandles.add(lookup.unreflect(getter)
                    .asType(MethodType.methodType(Object.class, entityClass)));
            setterHandles.add(lookup.unreflect(setter)
                    .asType(MethodType.methodType(void.class, entityClass, Object.class)));
            fieldVarHandles.add(entityLookup.findVarHandle(entityClass, fieldName, fieldType));
            setterValues[i - 1] = valueForType(fieldType);
            // 读基准消费真实字段状态，避免全 null 被常量折叠；五类路径读写同一实体同一批字段
            fieldVarHandles.get(i - 1).set(entity, setterValues[i - 1]);
            setterArgs[i - 1] = new Object[]{setterValues[i - 1]};

            reflectasmGetterIndexes[i - 1] = reflectasmMethodAccess.getIndex(getterName);
            reflectasmSetterIndexes[i - 1] = reflectasmMethodAccess.getIndex(setterName, fieldType);
            if (reflectasmGetterIndexes[i - 1] < 0 || reflectasmSetterIndexes[i - 1] < 0) {
                throw new IllegalStateException("Cannot find ReflectASM getter/setter for field: " + fieldName);
            }
            getterIndexes[i - 1] = methodAccessors.indexOfNameAndParams(getterName);
            setterIndexes[i - 1] = methodAccessors.indexOfNameAndParams(setterName, fieldType);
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
            entity.setField1((Integer) setterValues[1 - 1]);
            entity.setField2((Integer) setterValues[2 - 1]);
            entity.setField3((Integer) setterValues[3 - 1]);
            entity.setField4((Integer) setterValues[4 - 1]);
            entity.setField5((Integer) setterValues[5 - 1]);
            entity.setField6((Integer) setterValues[6 - 1]);
            entity.setField7((Integer) setterValues[7 - 1]);
            entity.setField8((Integer) setterValues[8 - 1]);
            entity.setField9((Integer) setterValues[9 - 1]);
            entity.setField10((Integer) setterValues[10 - 1]);
            entity.setField11((Integer) setterValues[11 - 1]);
            entity.setField12((Integer) setterValues[12 - 1]);
            entity.setField13((Integer) setterValues[13 - 1]);
            entity.setField14((Integer) setterValues[14 - 1]);
            entity.setField15((Integer) setterValues[15 - 1]);
            entity.setField16((Integer) setterValues[16 - 1]);
            entity.setField17((Integer) setterValues[17 - 1]);
            entity.setField18((Integer) setterValues[18 - 1]);
            entity.setField19((Integer) setterValues[19 - 1]);
            entity.setField20((Integer) setterValues[20 - 1]);
            entity.setField21((Integer) setterValues[21 - 1]);
            entity.setField22((Integer) setterValues[22 - 1]);
            entity.setField23((Integer) setterValues[23 - 1]);
            entity.setField24((Integer) setterValues[24 - 1]);
            entity.setField25((Integer) setterValues[25 - 1]);
            entity.setField26((Integer) setterValues[26 - 1]);
            entity.setField27((Integer) setterValues[27 - 1]);
            entity.setField28((Integer) setterValues[28 - 1]);
            entity.setField29((Integer) setterValues[29 - 1]);
            entity.setField30((Integer) setterValues[30 - 1]);
            entity.setField31((Integer) setterValues[31 - 1]);
            entity.setField32((Integer) setterValues[32 - 1]);
            entity.setField33((Integer) setterValues[33 - 1]);
            entity.setField34((Integer) setterValues[34 - 1]);
            entity.setField35((Integer) setterValues[35 - 1]);
            entity.setField36((Integer) setterValues[36 - 1]);
            entity.setField37((Integer) setterValues[37 - 1]);
            entity.setField38((Integer) setterValues[38 - 1]);
            entity.setField39((Integer) setterValues[39 - 1]);
            entity.setField40((Integer) setterValues[40 - 1]);
            entity.setField41((Integer) setterValues[41 - 1]);
            entity.setField42((Integer) setterValues[42 - 1]);
            entity.setField43((Integer) setterValues[43 - 1]);
            entity.setField44((Integer) setterValues[44 - 1]);
            entity.setField45((Integer) setterValues[45 - 1]);
            entity.setField46((Integer) setterValues[46 - 1]);
            entity.setField47((Integer) setterValues[47 - 1]);
            entity.setField48((Integer) setterValues[48 - 1]);
            entity.setField49((Integer) setterValues[49 - 1]);
            entity.setField50((Integer) setterValues[50 - 1]);
            entity.setField51((Integer) setterValues[51 - 1]);
            entity.setField52((Integer) setterValues[52 - 1]);
            entity.setField53((Integer) setterValues[53 - 1]);
            entity.setField54((Integer) setterValues[54 - 1]);
            entity.setField55((Integer) setterValues[55 - 1]);
            entity.setField56((Integer) setterValues[56 - 1]);
            entity.setField57((Integer) setterValues[57 - 1]);
            entity.setField58((Integer) setterValues[58 - 1]);
            entity.setField59((Integer) setterValues[59 - 1]);
            entity.setField60((Integer) setterValues[60 - 1]);
            entity.setField61((Integer) setterValues[61 - 1]);
            entity.setField62((Integer) setterValues[62 - 1]);
            entity.setField63((Integer) setterValues[63 - 1]);
            entity.setField64((Integer) setterValues[64 - 1]);
            entity.setField65((Integer) setterValues[65 - 1]);
            entity.setField66((Integer) setterValues[66 - 1]);
            entity.setField67((Integer) setterValues[67 - 1]);
            entity.setField68((Integer) setterValues[68 - 1]);
            entity.setField69((Integer) setterValues[69 - 1]);
            entity.setField70((Integer) setterValues[70 - 1]);
            entity.setField71((Integer) setterValues[71 - 1]);
            entity.setField72((Integer) setterValues[72 - 1]);
            entity.setField73((Integer) setterValues[73 - 1]);
            entity.setField74((Integer) setterValues[74 - 1]);
            entity.setField75((Integer) setterValues[75 - 1]);
            entity.setField76((Integer) setterValues[76 - 1]);
            entity.setField77((Integer) setterValues[77 - 1]);
            entity.setField78((Integer) setterValues[78 - 1]);
            entity.setField79((Integer) setterValues[79 - 1]);
            entity.setField80((Integer) setterValues[80 - 1]);
            entity.setField81((Integer) setterValues[81 - 1]);
            entity.setField82((Integer) setterValues[82 - 1]);
            entity.setField83((Integer) setterValues[83 - 1]);
            entity.setField84((Integer) setterValues[84 - 1]);
            entity.setField85((Integer) setterValues[85 - 1]);
            entity.setField86((Integer) setterValues[86 - 1]);
            entity.setField87((Integer) setterValues[87 - 1]);
            entity.setField88((Integer) setterValues[88 - 1]);
            entity.setField89((Integer) setterValues[89 - 1]);
            entity.setField90((Integer) setterValues[90 - 1]);
            entity.setField91((Integer) setterValues[91 - 1]);
            entity.setField92((Integer) setterValues[92 - 1]);
            entity.setField93((Integer) setterValues[93 - 1]);
            entity.setField94((Integer) setterValues[94 - 1]);
            entity.setField95((Integer) setterValues[95 - 1]);
            entity.setField96((Integer) setterValues[96 - 1]);
            entity.setField97((Integer) setterValues[97 - 1]);
            entity.setField98((Integer) setterValues[98 - 1]);
            entity.setField99((Integer) setterValues[99 - 1]);
            entity.setField100((Integer) setterValues[100 - 1]);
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
            blackhole.consume(reflectGetters.get(i).invoke(entity, NO_ARGS));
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
     * PF-002-07：ReflectASM MethodAccess 按索引遍历全部 getter。
     *
     * @param blackhole 消费每个 getter 的返回值
     */
    @Benchmark
    public void reflectasmGet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(reflectasmMethodAccess.invoke(entity, reflectasmGetterIndexes[i], NO_ARGS));
        }
    }

    /**
     * PF-002-07：ReflectASM MethodAccess 按索引遍历全部 setter，复用预分配参数数组。
     *
     * @param blackhole 消费读回的字段值
     */
    @Benchmark
    public void reflectasmSet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            reflectasmMethodAccess.invoke(entity, reflectasmSetterIndexes[i], setterArgs[i]);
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
            blackhole.consume(methodAccessors.invoke0(getterIndexes[i], entity));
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
     * 以完整类名运行该基准，避免与其他基准互相干扰。
     *
     * @param args JMH 运行参数
     * @throws Exception JMH 启动失败时抛出
     */
    /** PF-002-08：ByteBean 基础 invoker 直调读（无聚合路由）。 */
    @Benchmark
    public void byteBeanRawGet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(rawMethodInvoker.invoke0(getterIndexes[i], entity));
        }
    }

    /** PF-002-08：ByteBean 基础 invoker 直调写（无聚合路由）。 */
    @Benchmark
    public void byteBeanRawSet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            rawMethodInvoker.invoke1(setterIndexes[i], entity, WRITE_VALUE);
        }
        consumeAllFields(blackhole);
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker100Benchmark.class.getName()});
    }
}
