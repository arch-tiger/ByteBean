package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field250Entity;
import com.esotericsoftware.reflectasm.MethodAccess;
import io.github.archtiger.bytebean.core.MethodAccessors;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 批量 getter / setter 调用性能基准（JMH 用例 PF-002，规模 N = 250）。
 * <p>
 * 对比方式：DIRECT（编译期静态绑定，主基线）、REFLECT（Method.invoke）、
 * METHODHANDLE（invokeExact）、REFLECTASM（MethodAccess）、BYTEBEAN（MethodAccessors）。被测实体为 benchmarks 自维护的手写夹具，遍历其全部
 * getFieldX / setFieldX 方法（方法数 2N = 500），规模按 Bean 场景统一区间选取（10 / 100 / 200 / 250），与字段域、构造器域共用字段数 N（见 docs/core/性能基准/性能对照设计.md）；250 的 score≈0.137 位于回退区，阈值附近的密集扫描由 method.degrade 下的 MethodInvokerDegradeScoreBenchmark 覆盖。
 * <p>
 * 所有 setter 路径在遍历后统一读回全部字段交给 Blackhole，保证写操作不会被 JIT 消除，
 * 且各路径承担相同的读回开销；用例定义与判定标准见
 * {@code docs/core/性能基准/MethodInvokerJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@State(Scope.Benchmark)
public class MethodInvoker250Benchmark {

    /**
     * 被测实体的字段数，与夹具声明的字段数量一致。
     */
    private static final int FIELD_COUNT = 250;

    /**
     * 各对象类型的写入值均为编译期常量，避免基准方法内构造临时对象。
     */
    private static final Integer WRITE_VALUE = 100;
    private static final Long WRITE_VALUE_LONG = 100L;
    private static final String WRITE_VALUE_STRING = "100";
    private static final Double WRITE_VALUE_DOUBLE = 100.0;
    private static final Boolean WRITE_VALUE_BOOLEAN = Boolean.TRUE;
    private static final Float WRITE_VALUE_FLOAT = 100.0F;
    private static final Character WRITE_VALUE_CHARACTER = '1';
    private static final Short WRITE_VALUE_SHORT = (short) 100;
    private static final Byte WRITE_VALUE_BYTE = (byte) 100;

    /**
     * 五种方式共用的实体实例。
     */
    private Field250Entity entity;

    /**
     * 预热后的 getter / setter MethodHandle 列表。
     */
    private List<MethodHandle> getterHandles;
    private List<MethodHandle> setterHandles;

    /** 预热后的反射方法列表。 */
    private List<Method> reflectGetters;
    private List<Method> reflectSetters;

    /** setter 路径状态读回使用的 VarHandle 列表，保证所有路径消费同一份状态。 */
    private List<VarHandle> fieldVarHandles;

    /**
     * ReflectASM 方法访问器与全部 getter / setter 的索引。
     */
    private MethodAccess reflectasmMethodAccess;
    private int[] reflectasmGetterIndexes;
    private int[] reflectasmSetterIndexes;

    /** 预分配的空参数数组，getter 调用避免 varargs 每次分配。 */
    private static final Object[] NO_ARGS = new Object[0];

    /**
     * ByteBean 方法访问器与全部 getter / setter 的统一索引。
     */
    private MethodAccessors methodAccessors;
    private int[] getterIndexes;
    private int[] setterIndexes;

    /**
     * 按字段实际类型预先准备的写入值，避免基准方法内构造临时对象。
     */
    private Object[] setterValues;

    /**
     * 预分配的反射参数数组，避免 Method.invoke 每次调用时创建 varargs 数组。
     */
    private Object[][] setterArgs;

    /**
     * 一次性准备实体、反射方法、JDK 句柄、VarHandle 与 ByteBean 索引，基准方法内不做准备工作。
     *
     * @throws ReflectiveOperationException 方法或字段解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        // 反射、句柄与 ByteBean 索引均绑定到手写实体的同一个 Class
        final Class<?> entityClass = Field250Entity.class;
        entity = new Field250Entity();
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
        methodAccessors = Objects.requireNonNull(MethodAccessors.of(entityClass)).value();

        for (int i = 1; i <= FIELD_COUNT; i++) {
            final String fieldName = "field" + i;
            final String capitalizedName = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            final String getterName = "get" + capitalizedName;
            final String setterName = "set" + capitalizedName;

            // 按动态实体字段类型定位方法：N=250 的夹具由九种对象类型分段组成，不能统一按 Integer 定位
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
            blackhole.consume(entity.getField101());
            blackhole.consume(entity.getField102());
            blackhole.consume(entity.getField103());
            blackhole.consume(entity.getField104());
            blackhole.consume(entity.getField105());
            blackhole.consume(entity.getField106());
            blackhole.consume(entity.getField107());
            blackhole.consume(entity.getField108());
            blackhole.consume(entity.getField109());
            blackhole.consume(entity.getField110());
            blackhole.consume(entity.getField111());
            blackhole.consume(entity.getField112());
            blackhole.consume(entity.getField113());
            blackhole.consume(entity.getField114());
            blackhole.consume(entity.getField115());
            blackhole.consume(entity.getField116());
            blackhole.consume(entity.getField117());
            blackhole.consume(entity.getField118());
            blackhole.consume(entity.getField119());
            blackhole.consume(entity.getField120());
            blackhole.consume(entity.getField121());
            blackhole.consume(entity.getField122());
            blackhole.consume(entity.getField123());
            blackhole.consume(entity.getField124());
            blackhole.consume(entity.getField125());
            blackhole.consume(entity.getField126());
            blackhole.consume(entity.getField127());
            blackhole.consume(entity.getField128());
            blackhole.consume(entity.getField129());
            blackhole.consume(entity.getField130());
            blackhole.consume(entity.getField131());
            blackhole.consume(entity.getField132());
            blackhole.consume(entity.getField133());
            blackhole.consume(entity.getField134());
            blackhole.consume(entity.getField135());
            blackhole.consume(entity.getField136());
            blackhole.consume(entity.getField137());
            blackhole.consume(entity.getField138());
            blackhole.consume(entity.getField139());
            blackhole.consume(entity.getField140());
            blackhole.consume(entity.getField141());
            blackhole.consume(entity.getField142());
            blackhole.consume(entity.getField143());
            blackhole.consume(entity.getField144());
            blackhole.consume(entity.getField145());
            blackhole.consume(entity.getField146());
            blackhole.consume(entity.getField147());
            blackhole.consume(entity.getField148());
            blackhole.consume(entity.getField149());
            blackhole.consume(entity.getField150());
            blackhole.consume(entity.getField151());
            blackhole.consume(entity.getField152());
            blackhole.consume(entity.getField153());
            blackhole.consume(entity.getField154());
            blackhole.consume(entity.getField155());
            blackhole.consume(entity.getField156());
            blackhole.consume(entity.getField157());
            blackhole.consume(entity.getField158());
            blackhole.consume(entity.getField159());
            blackhole.consume(entity.getField160());
            blackhole.consume(entity.getField161());
            blackhole.consume(entity.getField162());
            blackhole.consume(entity.getField163());
            blackhole.consume(entity.getField164());
            blackhole.consume(entity.getField165());
            blackhole.consume(entity.getField166());
            blackhole.consume(entity.getField167());
            blackhole.consume(entity.getField168());
            blackhole.consume(entity.getField169());
            blackhole.consume(entity.getField170());
            blackhole.consume(entity.getField171());
            blackhole.consume(entity.getField172());
            blackhole.consume(entity.getField173());
            blackhole.consume(entity.getField174());
            blackhole.consume(entity.getField175());
            blackhole.consume(entity.getField176());
            blackhole.consume(entity.getField177());
            blackhole.consume(entity.getField178());
            blackhole.consume(entity.getField179());
            blackhole.consume(entity.getField180());
            blackhole.consume(entity.getField181());
            blackhole.consume(entity.getField182());
            blackhole.consume(entity.getField183());
            blackhole.consume(entity.getField184());
            blackhole.consume(entity.getField185());
            blackhole.consume(entity.getField186());
            blackhole.consume(entity.getField187());
            blackhole.consume(entity.getField188());
            blackhole.consume(entity.getField189());
            blackhole.consume(entity.getField190());
            blackhole.consume(entity.getField191());
            blackhole.consume(entity.getField192());
            blackhole.consume(entity.getField193());
            blackhole.consume(entity.getField194());
            blackhole.consume(entity.getField195());
            blackhole.consume(entity.getField196());
            blackhole.consume(entity.getField197());
            blackhole.consume(entity.getField198());
            blackhole.consume(entity.getField199());
            blackhole.consume(entity.getField200());
            blackhole.consume(entity.getField201());
            blackhole.consume(entity.getField202());
            blackhole.consume(entity.getField203());
            blackhole.consume(entity.getField204());
            blackhole.consume(entity.getField205());
            blackhole.consume(entity.getField206());
            blackhole.consume(entity.getField207());
            blackhole.consume(entity.getField208());
            blackhole.consume(entity.getField209());
            blackhole.consume(entity.getField210());
            blackhole.consume(entity.getField211());
            blackhole.consume(entity.getField212());
            blackhole.consume(entity.getField213());
            blackhole.consume(entity.getField214());
            blackhole.consume(entity.getField215());
            blackhole.consume(entity.getField216());
            blackhole.consume(entity.getField217());
            blackhole.consume(entity.getField218());
            blackhole.consume(entity.getField219());
            blackhole.consume(entity.getField220());
            blackhole.consume(entity.getField221());
            blackhole.consume(entity.getField222());
            blackhole.consume(entity.getField223());
            blackhole.consume(entity.getField224());
            blackhole.consume(entity.getField225());
            blackhole.consume(entity.getField226());
            blackhole.consume(entity.getField227());
            blackhole.consume(entity.getField228());
            blackhole.consume(entity.getField229());
            blackhole.consume(entity.getField230());
            blackhole.consume(entity.getField231());
            blackhole.consume(entity.getField232());
            blackhole.consume(entity.getField233());
            blackhole.consume(entity.getField234());
            blackhole.consume(entity.getField235());
            blackhole.consume(entity.getField236());
            blackhole.consume(entity.getField237());
            blackhole.consume(entity.getField238());
            blackhole.consume(entity.getField239());
            blackhole.consume(entity.getField240());
            blackhole.consume(entity.getField241());
            blackhole.consume(entity.getField242());
            blackhole.consume(entity.getField243());
            blackhole.consume(entity.getField244());
            blackhole.consume(entity.getField245());
            blackhole.consume(entity.getField246());
            blackhole.consume(entity.getField247());
            blackhole.consume(entity.getField248());
            blackhole.consume(entity.getField249());
            blackhole.consume(entity.getField250());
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
            entity.setField101((Integer) setterValues[101 - 1]);
            entity.setField102((Integer) setterValues[102 - 1]);
            entity.setField103((Integer) setterValues[103 - 1]);
            entity.setField104((Integer) setterValues[104 - 1]);
            entity.setField105((Integer) setterValues[105 - 1]);
            entity.setField106((Integer) setterValues[106 - 1]);
            entity.setField107((Integer) setterValues[107 - 1]);
            entity.setField108((Integer) setterValues[108 - 1]);
            entity.setField109((Integer) setterValues[109 - 1]);
            entity.setField110((Integer) setterValues[110 - 1]);
            entity.setField111((Integer) setterValues[111 - 1]);
            entity.setField112((Integer) setterValues[112 - 1]);
            entity.setField113((Integer) setterValues[113 - 1]);
            entity.setField114((Integer) setterValues[114 - 1]);
            entity.setField115((Integer) setterValues[115 - 1]);
            entity.setField116((Integer) setterValues[116 - 1]);
            entity.setField117((Integer) setterValues[117 - 1]);
            entity.setField118((Integer) setterValues[118 - 1]);
            entity.setField119((Integer) setterValues[119 - 1]);
            entity.setField120((Integer) setterValues[120 - 1]);
            entity.setField121((Integer) setterValues[121 - 1]);
            entity.setField122((Integer) setterValues[122 - 1]);
            entity.setField123((Integer) setterValues[123 - 1]);
            entity.setField124((Integer) setterValues[124 - 1]);
            entity.setField125((Integer) setterValues[125 - 1]);
            entity.setField126((Integer) setterValues[126 - 1]);
            entity.setField127((Integer) setterValues[127 - 1]);
            entity.setField128((Integer) setterValues[128 - 1]);
            entity.setField129((Integer) setterValues[129 - 1]);
            entity.setField130((Integer) setterValues[130 - 1]);
            entity.setField131((Integer) setterValues[131 - 1]);
            entity.setField132((Integer) setterValues[132 - 1]);
            entity.setField133((Integer) setterValues[133 - 1]);
            entity.setField134((Integer) setterValues[134 - 1]);
            entity.setField135((Integer) setterValues[135 - 1]);
            entity.setField136((Integer) setterValues[136 - 1]);
            entity.setField137((Integer) setterValues[137 - 1]);
            entity.setField138((Integer) setterValues[138 - 1]);
            entity.setField139((Integer) setterValues[139 - 1]);
            entity.setField140((Integer) setterValues[140 - 1]);
            entity.setField141((Integer) setterValues[141 - 1]);
            entity.setField142((Integer) setterValues[142 - 1]);
            entity.setField143((Integer) setterValues[143 - 1]);
            entity.setField144((Integer) setterValues[144 - 1]);
            entity.setField145((Integer) setterValues[145 - 1]);
            entity.setField146((Integer) setterValues[146 - 1]);
            entity.setField147((Integer) setterValues[147 - 1]);
            entity.setField148((Integer) setterValues[148 - 1]);
            entity.setField149((Integer) setterValues[149 - 1]);
            entity.setField150((Integer) setterValues[150 - 1]);
            entity.setField151((Integer) setterValues[151 - 1]);
            entity.setField152((Integer) setterValues[152 - 1]);
            entity.setField153((Integer) setterValues[153 - 1]);
            entity.setField154((Integer) setterValues[154 - 1]);
            entity.setField155((Integer) setterValues[155 - 1]);
            entity.setField156((Integer) setterValues[156 - 1]);
            entity.setField157((Integer) setterValues[157 - 1]);
            entity.setField158((Integer) setterValues[158 - 1]);
            entity.setField159((Integer) setterValues[159 - 1]);
            entity.setField160((Integer) setterValues[160 - 1]);
            entity.setField161((Integer) setterValues[161 - 1]);
            entity.setField162((Integer) setterValues[162 - 1]);
            entity.setField163((Integer) setterValues[163 - 1]);
            entity.setField164((Integer) setterValues[164 - 1]);
            entity.setField165((Integer) setterValues[165 - 1]);
            entity.setField166((Integer) setterValues[166 - 1]);
            entity.setField167((Integer) setterValues[167 - 1]);
            entity.setField168((Integer) setterValues[168 - 1]);
            entity.setField169((Integer) setterValues[169 - 1]);
            entity.setField170((Integer) setterValues[170 - 1]);
            entity.setField171((Integer) setterValues[171 - 1]);
            entity.setField172((Integer) setterValues[172 - 1]);
            entity.setField173((Integer) setterValues[173 - 1]);
            entity.setField174((Integer) setterValues[174 - 1]);
            entity.setField175((Integer) setterValues[175 - 1]);
            entity.setField176((Integer) setterValues[176 - 1]);
            entity.setField177((Integer) setterValues[177 - 1]);
            entity.setField178((Integer) setterValues[178 - 1]);
            entity.setField179((Integer) setterValues[179 - 1]);
            entity.setField180((Integer) setterValues[180 - 1]);
            entity.setField181((Integer) setterValues[181 - 1]);
            entity.setField182((Integer) setterValues[182 - 1]);
            entity.setField183((Integer) setterValues[183 - 1]);
            entity.setField184((Integer) setterValues[184 - 1]);
            entity.setField185((Integer) setterValues[185 - 1]);
            entity.setField186((Integer) setterValues[186 - 1]);
            entity.setField187((Integer) setterValues[187 - 1]);
            entity.setField188((Integer) setterValues[188 - 1]);
            entity.setField189((Integer) setterValues[189 - 1]);
            entity.setField190((Integer) setterValues[190 - 1]);
            entity.setField191((Integer) setterValues[191 - 1]);
            entity.setField192((Integer) setterValues[192 - 1]);
            entity.setField193((Integer) setterValues[193 - 1]);
            entity.setField194((Integer) setterValues[194 - 1]);
            entity.setField195((Integer) setterValues[195 - 1]);
            entity.setField196((Integer) setterValues[196 - 1]);
            entity.setField197((Integer) setterValues[197 - 1]);
            entity.setField198((Integer) setterValues[198 - 1]);
            entity.setField199((Integer) setterValues[199 - 1]);
            entity.setField200((Integer) setterValues[200 - 1]);
            entity.setField201((Integer) setterValues[201 - 1]);
            entity.setField202((Integer) setterValues[202 - 1]);
            entity.setField203((Integer) setterValues[203 - 1]);
            entity.setField204((Integer) setterValues[204 - 1]);
            entity.setField205((Integer) setterValues[205 - 1]);
            entity.setField206((Integer) setterValues[206 - 1]);
            entity.setField207((Integer) setterValues[207 - 1]);
            entity.setField208((Integer) setterValues[208 - 1]);
            entity.setField209((Integer) setterValues[209 - 1]);
            entity.setField210((Integer) setterValues[210 - 1]);
            entity.setField211((Integer) setterValues[211 - 1]);
            entity.setField212((Integer) setterValues[212 - 1]);
            entity.setField213((Integer) setterValues[213 - 1]);
            entity.setField214((Integer) setterValues[214 - 1]);
            entity.setField215((Integer) setterValues[215 - 1]);
            entity.setField216((Integer) setterValues[216 - 1]);
            entity.setField217((Integer) setterValues[217 - 1]);
            entity.setField218((Integer) setterValues[218 - 1]);
            entity.setField219((Integer) setterValues[219 - 1]);
            entity.setField220((Integer) setterValues[220 - 1]);
            entity.setField221((Integer) setterValues[221 - 1]);
            entity.setField222((Integer) setterValues[222 - 1]);
            entity.setField223((Integer) setterValues[223 - 1]);
            entity.setField224((Integer) setterValues[224 - 1]);
            entity.setField225((Integer) setterValues[225 - 1]);
            entity.setField226((Integer) setterValues[226 - 1]);
            entity.setField227((Integer) setterValues[227 - 1]);
            entity.setField228((Integer) setterValues[228 - 1]);
            entity.setField229((Integer) setterValues[229 - 1]);
            entity.setField230((Integer) setterValues[230 - 1]);
            entity.setField231((Integer) setterValues[231 - 1]);
            entity.setField232((Integer) setterValues[232 - 1]);
            entity.setField233((Integer) setterValues[233 - 1]);
            entity.setField234((Integer) setterValues[234 - 1]);
            entity.setField235((Integer) setterValues[235 - 1]);
            entity.setField236((Integer) setterValues[236 - 1]);
            entity.setField237((Integer) setterValues[237 - 1]);
            entity.setField238((Integer) setterValues[238 - 1]);
            entity.setField239((Integer) setterValues[239 - 1]);
            entity.setField240((Integer) setterValues[240 - 1]);
            entity.setField241((Integer) setterValues[241 - 1]);
            entity.setField242((Integer) setterValues[242 - 1]);
            entity.setField243((Integer) setterValues[243 - 1]);
            entity.setField244((Integer) setterValues[244 - 1]);
            entity.setField245((Integer) setterValues[245 - 1]);
            entity.setField246((Integer) setterValues[246 - 1]);
            entity.setField247((Integer) setterValues[247 - 1]);
            entity.setField248((Integer) setterValues[248 - 1]);
            entity.setField249((Integer) setterValues[249 - 1]);
            entity.setField250((Integer) setterValues[250 - 1]);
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
     * 以完整类名运行该基准，避免与其他基准互相干扰。
     *
     * @param args JMH 运行参数
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker250Benchmark.class.getName()});
    }
}
