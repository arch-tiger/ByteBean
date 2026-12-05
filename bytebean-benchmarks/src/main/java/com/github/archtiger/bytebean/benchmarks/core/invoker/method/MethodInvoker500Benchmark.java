package com.github.archtiger.bytebean.benchmarks.core.invoker.method;

import cn.hutool.core.util.ReflectUtil;
import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field500Entity;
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
 * 批量 getter / setter 调用性能基准（JMH 用例 PF-002，规模 N = 500）。
 * <p>
 * 对比方式：DIRECT（编译期静态绑定，主基线）、REFLECT（Method.invoke）、HUTOOL（ReflectUtil.invoke）、
 * METHODHANDLE（invokeExact）、BYTEBEAN（MethodAccessors）；VARHANDLE 仅作字段直读参考值，
 * 不参与方法调用方式的比值判定（用例文档已登记该例外）。被测实体为 Field500Entity，遍历其全部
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
public class MethodInvoker500Benchmark {

    /** 被测实体的字段数，与夹具声明的字段数量一致。 */
    private static final int FIELD_COUNT = 500;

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
    private Field500Entity entity;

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
        entity = new Field500Entity();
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
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(Field500Entity.class, lookup);
        methodAccessors = MethodAccessors.of(Field500Entity.class);

        for (int i = 1; i <= FIELD_COUNT; i++) {
            final String fieldName = "field" + i;
            final String capitalizedName = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            final String getterName = "get" + capitalizedName;
            final String setterName = "set" + capitalizedName;

            // 按夹具实际字段类型定位方法：N=1000 的夹具由九种对象类型分段组成，不能统一按 Integer 定位
            final Class<?> fieldType = Field500Entity.class.getDeclaredField(fieldName).getType();
            final Method getter = Field500Entity.class.getMethod(getterName);
            final Method setter = Field500Entity.class.getMethod(setterName, fieldType);
            reflectGetters.add(getter);
            reflectSetters.add(setter);
            // 句柄签名在 Setup 中统一为 Object，invokeExact 调用点无需按字段类型分支；转换成本不计入基准
            getterHandles.add(lookup.unreflect(getter)
                    .asType(MethodType.methodType(Object.class, Field500Entity.class)));
            setterHandles.add(lookup.unreflect(setter)
                    .asType(MethodType.methodType(void.class, Field500Entity.class, Object.class)));
            fieldVarHandles.add(entityLookup.findVarHandle(Field500Entity.class, fieldName, fieldType));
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
        blackhole.consume(entity.getField251());
        blackhole.consume(entity.getField252());
        blackhole.consume(entity.getField253());
        blackhole.consume(entity.getField254());
        blackhole.consume(entity.getField255());
        blackhole.consume(entity.getField256());
        blackhole.consume(entity.getField257());
        blackhole.consume(entity.getField258());
        blackhole.consume(entity.getField259());
        blackhole.consume(entity.getField260());
        blackhole.consume(entity.getField261());
        blackhole.consume(entity.getField262());
        blackhole.consume(entity.getField263());
        blackhole.consume(entity.getField264());
        blackhole.consume(entity.getField265());
        blackhole.consume(entity.getField266());
        blackhole.consume(entity.getField267());
        blackhole.consume(entity.getField268());
        blackhole.consume(entity.getField269());
        blackhole.consume(entity.getField270());
        blackhole.consume(entity.getField271());
        blackhole.consume(entity.getField272());
        blackhole.consume(entity.getField273());
        blackhole.consume(entity.getField274());
        blackhole.consume(entity.getField275());
        blackhole.consume(entity.getField276());
        blackhole.consume(entity.getField277());
        blackhole.consume(entity.getField278());
        blackhole.consume(entity.getField279());
        blackhole.consume(entity.getField280());
        blackhole.consume(entity.getField281());
        blackhole.consume(entity.getField282());
        blackhole.consume(entity.getField283());
        blackhole.consume(entity.getField284());
        blackhole.consume(entity.getField285());
        blackhole.consume(entity.getField286());
        blackhole.consume(entity.getField287());
        blackhole.consume(entity.getField288());
        blackhole.consume(entity.getField289());
        blackhole.consume(entity.getField290());
        blackhole.consume(entity.getField291());
        blackhole.consume(entity.getField292());
        blackhole.consume(entity.getField293());
        blackhole.consume(entity.getField294());
        blackhole.consume(entity.getField295());
        blackhole.consume(entity.getField296());
        blackhole.consume(entity.getField297());
        blackhole.consume(entity.getField298());
        blackhole.consume(entity.getField299());
        blackhole.consume(entity.getField300());
        blackhole.consume(entity.getField301());
        blackhole.consume(entity.getField302());
        blackhole.consume(entity.getField303());
        blackhole.consume(entity.getField304());
        blackhole.consume(entity.getField305());
        blackhole.consume(entity.getField306());
        blackhole.consume(entity.getField307());
        blackhole.consume(entity.getField308());
        blackhole.consume(entity.getField309());
        blackhole.consume(entity.getField310());
        blackhole.consume(entity.getField311());
        blackhole.consume(entity.getField312());
        blackhole.consume(entity.getField313());
        blackhole.consume(entity.getField314());
        blackhole.consume(entity.getField315());
        blackhole.consume(entity.getField316());
        blackhole.consume(entity.getField317());
        blackhole.consume(entity.getField318());
        blackhole.consume(entity.getField319());
        blackhole.consume(entity.getField320());
        blackhole.consume(entity.getField321());
        blackhole.consume(entity.getField322());
        blackhole.consume(entity.getField323());
        blackhole.consume(entity.getField324());
        blackhole.consume(entity.getField325());
        blackhole.consume(entity.getField326());
        blackhole.consume(entity.getField327());
        blackhole.consume(entity.getField328());
        blackhole.consume(entity.getField329());
        blackhole.consume(entity.getField330());
        blackhole.consume(entity.getField331());
        blackhole.consume(entity.getField332());
        blackhole.consume(entity.getField333());
        blackhole.consume(entity.getField334());
        blackhole.consume(entity.getField335());
        blackhole.consume(entity.getField336());
        blackhole.consume(entity.getField337());
        blackhole.consume(entity.getField338());
        blackhole.consume(entity.getField339());
        blackhole.consume(entity.getField340());
        blackhole.consume(entity.getField341());
        blackhole.consume(entity.getField342());
        blackhole.consume(entity.getField343());
        blackhole.consume(entity.getField344());
        blackhole.consume(entity.getField345());
        blackhole.consume(entity.getField346());
        blackhole.consume(entity.getField347());
        blackhole.consume(entity.getField348());
        blackhole.consume(entity.getField349());
        blackhole.consume(entity.getField350());
        blackhole.consume(entity.getField351());
        blackhole.consume(entity.getField352());
        blackhole.consume(entity.getField353());
        blackhole.consume(entity.getField354());
        blackhole.consume(entity.getField355());
        blackhole.consume(entity.getField356());
        blackhole.consume(entity.getField357());
        blackhole.consume(entity.getField358());
        blackhole.consume(entity.getField359());
        blackhole.consume(entity.getField360());
        blackhole.consume(entity.getField361());
        blackhole.consume(entity.getField362());
        blackhole.consume(entity.getField363());
        blackhole.consume(entity.getField364());
        blackhole.consume(entity.getField365());
        blackhole.consume(entity.getField366());
        blackhole.consume(entity.getField367());
        blackhole.consume(entity.getField368());
        blackhole.consume(entity.getField369());
        blackhole.consume(entity.getField370());
        blackhole.consume(entity.getField371());
        blackhole.consume(entity.getField372());
        blackhole.consume(entity.getField373());
        blackhole.consume(entity.getField374());
        blackhole.consume(entity.getField375());
        blackhole.consume(entity.getField376());
        blackhole.consume(entity.getField377());
        blackhole.consume(entity.getField378());
        blackhole.consume(entity.getField379());
        blackhole.consume(entity.getField380());
        blackhole.consume(entity.getField381());
        blackhole.consume(entity.getField382());
        blackhole.consume(entity.getField383());
        blackhole.consume(entity.getField384());
        blackhole.consume(entity.getField385());
        blackhole.consume(entity.getField386());
        blackhole.consume(entity.getField387());
        blackhole.consume(entity.getField388());
        blackhole.consume(entity.getField389());
        blackhole.consume(entity.getField390());
        blackhole.consume(entity.getField391());
        blackhole.consume(entity.getField392());
        blackhole.consume(entity.getField393());
        blackhole.consume(entity.getField394());
        blackhole.consume(entity.getField395());
        blackhole.consume(entity.getField396());
        blackhole.consume(entity.getField397());
        blackhole.consume(entity.getField398());
        blackhole.consume(entity.getField399());
        blackhole.consume(entity.getField400());
        blackhole.consume(entity.getField401());
        blackhole.consume(entity.getField402());
        blackhole.consume(entity.getField403());
        blackhole.consume(entity.getField404());
        blackhole.consume(entity.getField405());
        blackhole.consume(entity.getField406());
        blackhole.consume(entity.getField407());
        blackhole.consume(entity.getField408());
        blackhole.consume(entity.getField409());
        blackhole.consume(entity.getField410());
        blackhole.consume(entity.getField411());
        blackhole.consume(entity.getField412());
        blackhole.consume(entity.getField413());
        blackhole.consume(entity.getField414());
        blackhole.consume(entity.getField415());
        blackhole.consume(entity.getField416());
        blackhole.consume(entity.getField417());
        blackhole.consume(entity.getField418());
        blackhole.consume(entity.getField419());
        blackhole.consume(entity.getField420());
        blackhole.consume(entity.getField421());
        blackhole.consume(entity.getField422());
        blackhole.consume(entity.getField423());
        blackhole.consume(entity.getField424());
        blackhole.consume(entity.getField425());
        blackhole.consume(entity.getField426());
        blackhole.consume(entity.getField427());
        blackhole.consume(entity.getField428());
        blackhole.consume(entity.getField429());
        blackhole.consume(entity.getField430());
        blackhole.consume(entity.getField431());
        blackhole.consume(entity.getField432());
        blackhole.consume(entity.getField433());
        blackhole.consume(entity.getField434());
        blackhole.consume(entity.getField435());
        blackhole.consume(entity.getField436());
        blackhole.consume(entity.getField437());
        blackhole.consume(entity.getField438());
        blackhole.consume(entity.getField439());
        blackhole.consume(entity.getField440());
        blackhole.consume(entity.getField441());
        blackhole.consume(entity.getField442());
        blackhole.consume(entity.getField443());
        blackhole.consume(entity.getField444());
        blackhole.consume(entity.getField445());
        blackhole.consume(entity.getField446());
        blackhole.consume(entity.getField447());
        blackhole.consume(entity.getField448());
        blackhole.consume(entity.getField449());
        blackhole.consume(entity.getField450());
        blackhole.consume(entity.getField451());
        blackhole.consume(entity.getField452());
        blackhole.consume(entity.getField453());
        blackhole.consume(entity.getField454());
        blackhole.consume(entity.getField455());
        blackhole.consume(entity.getField456());
        blackhole.consume(entity.getField457());
        blackhole.consume(entity.getField458());
        blackhole.consume(entity.getField459());
        blackhole.consume(entity.getField460());
        blackhole.consume(entity.getField461());
        blackhole.consume(entity.getField462());
        blackhole.consume(entity.getField463());
        blackhole.consume(entity.getField464());
        blackhole.consume(entity.getField465());
        blackhole.consume(entity.getField466());
        blackhole.consume(entity.getField467());
        blackhole.consume(entity.getField468());
        blackhole.consume(entity.getField469());
        blackhole.consume(entity.getField470());
        blackhole.consume(entity.getField471());
        blackhole.consume(entity.getField472());
        blackhole.consume(entity.getField473());
        blackhole.consume(entity.getField474());
        blackhole.consume(entity.getField475());
        blackhole.consume(entity.getField476());
        blackhole.consume(entity.getField477());
        blackhole.consume(entity.getField478());
        blackhole.consume(entity.getField479());
        blackhole.consume(entity.getField480());
        blackhole.consume(entity.getField481());
        blackhole.consume(entity.getField482());
        blackhole.consume(entity.getField483());
        blackhole.consume(entity.getField484());
        blackhole.consume(entity.getField485());
        blackhole.consume(entity.getField486());
        blackhole.consume(entity.getField487());
        blackhole.consume(entity.getField488());
        blackhole.consume(entity.getField489());
        blackhole.consume(entity.getField490());
        blackhole.consume(entity.getField491());
        blackhole.consume(entity.getField492());
        blackhole.consume(entity.getField493());
        blackhole.consume(entity.getField494());
        blackhole.consume(entity.getField495());
        blackhole.consume(entity.getField496());
        blackhole.consume(entity.getField497());
        blackhole.consume(entity.getField498());
        blackhole.consume(entity.getField499());
        blackhole.consume(entity.getField500());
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
        entity.setField101(WRITE_VALUE);
        entity.setField102(WRITE_VALUE);
        entity.setField103(WRITE_VALUE);
        entity.setField104(WRITE_VALUE);
        entity.setField105(WRITE_VALUE);
        entity.setField106(WRITE_VALUE);
        entity.setField107(WRITE_VALUE);
        entity.setField108(WRITE_VALUE);
        entity.setField109(WRITE_VALUE);
        entity.setField110(WRITE_VALUE);
        entity.setField111(WRITE_VALUE);
        entity.setField112(WRITE_VALUE);
        entity.setField113(WRITE_VALUE);
        entity.setField114(WRITE_VALUE);
        entity.setField115(WRITE_VALUE);
        entity.setField116(WRITE_VALUE);
        entity.setField117(WRITE_VALUE);
        entity.setField118(WRITE_VALUE);
        entity.setField119(WRITE_VALUE);
        entity.setField120(WRITE_VALUE);
        entity.setField121(WRITE_VALUE);
        entity.setField122(WRITE_VALUE);
        entity.setField123(WRITE_VALUE);
        entity.setField124(WRITE_VALUE);
        entity.setField125(WRITE_VALUE);
        entity.setField126(WRITE_VALUE);
        entity.setField127(WRITE_VALUE);
        entity.setField128(WRITE_VALUE);
        entity.setField129(WRITE_VALUE);
        entity.setField130(WRITE_VALUE);
        entity.setField131(WRITE_VALUE);
        entity.setField132(WRITE_VALUE);
        entity.setField133(WRITE_VALUE);
        entity.setField134(WRITE_VALUE);
        entity.setField135(WRITE_VALUE);
        entity.setField136(WRITE_VALUE);
        entity.setField137(WRITE_VALUE);
        entity.setField138(WRITE_VALUE);
        entity.setField139(WRITE_VALUE);
        entity.setField140(WRITE_VALUE);
        entity.setField141(WRITE_VALUE);
        entity.setField142(WRITE_VALUE);
        entity.setField143(WRITE_VALUE);
        entity.setField144(WRITE_VALUE);
        entity.setField145(WRITE_VALUE);
        entity.setField146(WRITE_VALUE);
        entity.setField147(WRITE_VALUE);
        entity.setField148(WRITE_VALUE);
        entity.setField149(WRITE_VALUE);
        entity.setField150(WRITE_VALUE);
        entity.setField151(WRITE_VALUE);
        entity.setField152(WRITE_VALUE);
        entity.setField153(WRITE_VALUE);
        entity.setField154(WRITE_VALUE);
        entity.setField155(WRITE_VALUE);
        entity.setField156(WRITE_VALUE);
        entity.setField157(WRITE_VALUE);
        entity.setField158(WRITE_VALUE);
        entity.setField159(WRITE_VALUE);
        entity.setField160(WRITE_VALUE);
        entity.setField161(WRITE_VALUE);
        entity.setField162(WRITE_VALUE);
        entity.setField163(WRITE_VALUE);
        entity.setField164(WRITE_VALUE);
        entity.setField165(WRITE_VALUE);
        entity.setField166(WRITE_VALUE);
        entity.setField167(WRITE_VALUE);
        entity.setField168(WRITE_VALUE);
        entity.setField169(WRITE_VALUE);
        entity.setField170(WRITE_VALUE);
        entity.setField171(WRITE_VALUE);
        entity.setField172(WRITE_VALUE);
        entity.setField173(WRITE_VALUE);
        entity.setField174(WRITE_VALUE);
        entity.setField175(WRITE_VALUE);
        entity.setField176(WRITE_VALUE);
        entity.setField177(WRITE_VALUE);
        entity.setField178(WRITE_VALUE);
        entity.setField179(WRITE_VALUE);
        entity.setField180(WRITE_VALUE);
        entity.setField181(WRITE_VALUE);
        entity.setField182(WRITE_VALUE);
        entity.setField183(WRITE_VALUE);
        entity.setField184(WRITE_VALUE);
        entity.setField185(WRITE_VALUE);
        entity.setField186(WRITE_VALUE);
        entity.setField187(WRITE_VALUE);
        entity.setField188(WRITE_VALUE);
        entity.setField189(WRITE_VALUE);
        entity.setField190(WRITE_VALUE);
        entity.setField191(WRITE_VALUE);
        entity.setField192(WRITE_VALUE);
        entity.setField193(WRITE_VALUE);
        entity.setField194(WRITE_VALUE);
        entity.setField195(WRITE_VALUE);
        entity.setField196(WRITE_VALUE);
        entity.setField197(WRITE_VALUE);
        entity.setField198(WRITE_VALUE);
        entity.setField199(WRITE_VALUE);
        entity.setField200(WRITE_VALUE);
        entity.setField201(WRITE_VALUE);
        entity.setField202(WRITE_VALUE);
        entity.setField203(WRITE_VALUE);
        entity.setField204(WRITE_VALUE);
        entity.setField205(WRITE_VALUE);
        entity.setField206(WRITE_VALUE);
        entity.setField207(WRITE_VALUE);
        entity.setField208(WRITE_VALUE);
        entity.setField209(WRITE_VALUE);
        entity.setField210(WRITE_VALUE);
        entity.setField211(WRITE_VALUE);
        entity.setField212(WRITE_VALUE);
        entity.setField213(WRITE_VALUE);
        entity.setField214(WRITE_VALUE);
        entity.setField215(WRITE_VALUE);
        entity.setField216(WRITE_VALUE);
        entity.setField217(WRITE_VALUE);
        entity.setField218(WRITE_VALUE);
        entity.setField219(WRITE_VALUE);
        entity.setField220(WRITE_VALUE);
        entity.setField221(WRITE_VALUE);
        entity.setField222(WRITE_VALUE);
        entity.setField223(WRITE_VALUE);
        entity.setField224(WRITE_VALUE);
        entity.setField225(WRITE_VALUE);
        entity.setField226(WRITE_VALUE);
        entity.setField227(WRITE_VALUE);
        entity.setField228(WRITE_VALUE);
        entity.setField229(WRITE_VALUE);
        entity.setField230(WRITE_VALUE);
        entity.setField231(WRITE_VALUE);
        entity.setField232(WRITE_VALUE);
        entity.setField233(WRITE_VALUE);
        entity.setField234(WRITE_VALUE);
        entity.setField235(WRITE_VALUE);
        entity.setField236(WRITE_VALUE);
        entity.setField237(WRITE_VALUE);
        entity.setField238(WRITE_VALUE);
        entity.setField239(WRITE_VALUE);
        entity.setField240(WRITE_VALUE);
        entity.setField241(WRITE_VALUE);
        entity.setField242(WRITE_VALUE);
        entity.setField243(WRITE_VALUE);
        entity.setField244(WRITE_VALUE);
        entity.setField245(WRITE_VALUE);
        entity.setField246(WRITE_VALUE);
        entity.setField247(WRITE_VALUE);
        entity.setField248(WRITE_VALUE);
        entity.setField249(WRITE_VALUE);
        entity.setField250(WRITE_VALUE);
        entity.setField251(WRITE_VALUE);
        entity.setField252(WRITE_VALUE);
        entity.setField253(WRITE_VALUE);
        entity.setField254(WRITE_VALUE);
        entity.setField255(WRITE_VALUE);
        entity.setField256(WRITE_VALUE);
        entity.setField257(WRITE_VALUE);
        entity.setField258(WRITE_VALUE);
        entity.setField259(WRITE_VALUE);
        entity.setField260(WRITE_VALUE);
        entity.setField261(WRITE_VALUE);
        entity.setField262(WRITE_VALUE);
        entity.setField263(WRITE_VALUE);
        entity.setField264(WRITE_VALUE);
        entity.setField265(WRITE_VALUE);
        entity.setField266(WRITE_VALUE);
        entity.setField267(WRITE_VALUE);
        entity.setField268(WRITE_VALUE);
        entity.setField269(WRITE_VALUE);
        entity.setField270(WRITE_VALUE);
        entity.setField271(WRITE_VALUE);
        entity.setField272(WRITE_VALUE);
        entity.setField273(WRITE_VALUE);
        entity.setField274(WRITE_VALUE);
        entity.setField275(WRITE_VALUE);
        entity.setField276(WRITE_VALUE);
        entity.setField277(WRITE_VALUE);
        entity.setField278(WRITE_VALUE);
        entity.setField279(WRITE_VALUE);
        entity.setField280(WRITE_VALUE);
        entity.setField281(WRITE_VALUE);
        entity.setField282(WRITE_VALUE);
        entity.setField283(WRITE_VALUE);
        entity.setField284(WRITE_VALUE);
        entity.setField285(WRITE_VALUE);
        entity.setField286(WRITE_VALUE);
        entity.setField287(WRITE_VALUE);
        entity.setField288(WRITE_VALUE);
        entity.setField289(WRITE_VALUE);
        entity.setField290(WRITE_VALUE);
        entity.setField291(WRITE_VALUE);
        entity.setField292(WRITE_VALUE);
        entity.setField293(WRITE_VALUE);
        entity.setField294(WRITE_VALUE);
        entity.setField295(WRITE_VALUE);
        entity.setField296(WRITE_VALUE);
        entity.setField297(WRITE_VALUE);
        entity.setField298(WRITE_VALUE);
        entity.setField299(WRITE_VALUE);
        entity.setField300(WRITE_VALUE);
        entity.setField301(WRITE_VALUE);
        entity.setField302(WRITE_VALUE);
        entity.setField303(WRITE_VALUE);
        entity.setField304(WRITE_VALUE);
        entity.setField305(WRITE_VALUE);
        entity.setField306(WRITE_VALUE);
        entity.setField307(WRITE_VALUE);
        entity.setField308(WRITE_VALUE);
        entity.setField309(WRITE_VALUE);
        entity.setField310(WRITE_VALUE);
        entity.setField311(WRITE_VALUE);
        entity.setField312(WRITE_VALUE);
        entity.setField313(WRITE_VALUE);
        entity.setField314(WRITE_VALUE);
        entity.setField315(WRITE_VALUE);
        entity.setField316(WRITE_VALUE);
        entity.setField317(WRITE_VALUE);
        entity.setField318(WRITE_VALUE);
        entity.setField319(WRITE_VALUE);
        entity.setField320(WRITE_VALUE);
        entity.setField321(WRITE_VALUE);
        entity.setField322(WRITE_VALUE);
        entity.setField323(WRITE_VALUE);
        entity.setField324(WRITE_VALUE);
        entity.setField325(WRITE_VALUE);
        entity.setField326(WRITE_VALUE);
        entity.setField327(WRITE_VALUE);
        entity.setField328(WRITE_VALUE);
        entity.setField329(WRITE_VALUE);
        entity.setField330(WRITE_VALUE);
        entity.setField331(WRITE_VALUE);
        entity.setField332(WRITE_VALUE);
        entity.setField333(WRITE_VALUE);
        entity.setField334(WRITE_VALUE);
        entity.setField335(WRITE_VALUE);
        entity.setField336(WRITE_VALUE);
        entity.setField337(WRITE_VALUE);
        entity.setField338(WRITE_VALUE);
        entity.setField339(WRITE_VALUE);
        entity.setField340(WRITE_VALUE);
        entity.setField341(WRITE_VALUE);
        entity.setField342(WRITE_VALUE);
        entity.setField343(WRITE_VALUE);
        entity.setField344(WRITE_VALUE);
        entity.setField345(WRITE_VALUE);
        entity.setField346(WRITE_VALUE);
        entity.setField347(WRITE_VALUE);
        entity.setField348(WRITE_VALUE);
        entity.setField349(WRITE_VALUE);
        entity.setField350(WRITE_VALUE);
        entity.setField351(WRITE_VALUE);
        entity.setField352(WRITE_VALUE);
        entity.setField353(WRITE_VALUE);
        entity.setField354(WRITE_VALUE);
        entity.setField355(WRITE_VALUE);
        entity.setField356(WRITE_VALUE);
        entity.setField357(WRITE_VALUE);
        entity.setField358(WRITE_VALUE);
        entity.setField359(WRITE_VALUE);
        entity.setField360(WRITE_VALUE);
        entity.setField361(WRITE_VALUE);
        entity.setField362(WRITE_VALUE);
        entity.setField363(WRITE_VALUE);
        entity.setField364(WRITE_VALUE);
        entity.setField365(WRITE_VALUE);
        entity.setField366(WRITE_VALUE);
        entity.setField367(WRITE_VALUE);
        entity.setField368(WRITE_VALUE);
        entity.setField369(WRITE_VALUE);
        entity.setField370(WRITE_VALUE);
        entity.setField371(WRITE_VALUE);
        entity.setField372(WRITE_VALUE);
        entity.setField373(WRITE_VALUE);
        entity.setField374(WRITE_VALUE);
        entity.setField375(WRITE_VALUE);
        entity.setField376(WRITE_VALUE);
        entity.setField377(WRITE_VALUE);
        entity.setField378(WRITE_VALUE);
        entity.setField379(WRITE_VALUE);
        entity.setField380(WRITE_VALUE);
        entity.setField381(WRITE_VALUE);
        entity.setField382(WRITE_VALUE);
        entity.setField383(WRITE_VALUE);
        entity.setField384(WRITE_VALUE);
        entity.setField385(WRITE_VALUE);
        entity.setField386(WRITE_VALUE);
        entity.setField387(WRITE_VALUE);
        entity.setField388(WRITE_VALUE);
        entity.setField389(WRITE_VALUE);
        entity.setField390(WRITE_VALUE);
        entity.setField391(WRITE_VALUE);
        entity.setField392(WRITE_VALUE);
        entity.setField393(WRITE_VALUE);
        entity.setField394(WRITE_VALUE);
        entity.setField395(WRITE_VALUE);
        entity.setField396(WRITE_VALUE);
        entity.setField397(WRITE_VALUE);
        entity.setField398(WRITE_VALUE);
        entity.setField399(WRITE_VALUE);
        entity.setField400(WRITE_VALUE);
        entity.setField401(WRITE_VALUE);
        entity.setField402(WRITE_VALUE);
        entity.setField403(WRITE_VALUE);
        entity.setField404(WRITE_VALUE);
        entity.setField405(WRITE_VALUE);
        entity.setField406(WRITE_VALUE);
        entity.setField407(WRITE_VALUE);
        entity.setField408(WRITE_VALUE);
        entity.setField409(WRITE_VALUE);
        entity.setField410(WRITE_VALUE);
        entity.setField411(WRITE_VALUE);
        entity.setField412(WRITE_VALUE);
        entity.setField413(WRITE_VALUE);
        entity.setField414(WRITE_VALUE);
        entity.setField415(WRITE_VALUE);
        entity.setField416(WRITE_VALUE);
        entity.setField417(WRITE_VALUE);
        entity.setField418(WRITE_VALUE);
        entity.setField419(WRITE_VALUE);
        entity.setField420(WRITE_VALUE);
        entity.setField421(WRITE_VALUE);
        entity.setField422(WRITE_VALUE);
        entity.setField423(WRITE_VALUE);
        entity.setField424(WRITE_VALUE);
        entity.setField425(WRITE_VALUE);
        entity.setField426(WRITE_VALUE);
        entity.setField427(WRITE_VALUE);
        entity.setField428(WRITE_VALUE);
        entity.setField429(WRITE_VALUE);
        entity.setField430(WRITE_VALUE);
        entity.setField431(WRITE_VALUE);
        entity.setField432(WRITE_VALUE);
        entity.setField433(WRITE_VALUE);
        entity.setField434(WRITE_VALUE);
        entity.setField435(WRITE_VALUE);
        entity.setField436(WRITE_VALUE);
        entity.setField437(WRITE_VALUE);
        entity.setField438(WRITE_VALUE);
        entity.setField439(WRITE_VALUE);
        entity.setField440(WRITE_VALUE);
        entity.setField441(WRITE_VALUE);
        entity.setField442(WRITE_VALUE);
        entity.setField443(WRITE_VALUE);
        entity.setField444(WRITE_VALUE);
        entity.setField445(WRITE_VALUE);
        entity.setField446(WRITE_VALUE);
        entity.setField447(WRITE_VALUE);
        entity.setField448(WRITE_VALUE);
        entity.setField449(WRITE_VALUE);
        entity.setField450(WRITE_VALUE);
        entity.setField451(WRITE_VALUE);
        entity.setField452(WRITE_VALUE);
        entity.setField453(WRITE_VALUE);
        entity.setField454(WRITE_VALUE);
        entity.setField455(WRITE_VALUE);
        entity.setField456(WRITE_VALUE);
        entity.setField457(WRITE_VALUE);
        entity.setField458(WRITE_VALUE);
        entity.setField459(WRITE_VALUE);
        entity.setField460(WRITE_VALUE);
        entity.setField461(WRITE_VALUE);
        entity.setField462(WRITE_VALUE);
        entity.setField463(WRITE_VALUE);
        entity.setField464(WRITE_VALUE);
        entity.setField465(WRITE_VALUE);
        entity.setField466(WRITE_VALUE);
        entity.setField467(WRITE_VALUE);
        entity.setField468(WRITE_VALUE);
        entity.setField469(WRITE_VALUE);
        entity.setField470(WRITE_VALUE);
        entity.setField471(WRITE_VALUE);
        entity.setField472(WRITE_VALUE);
        entity.setField473(WRITE_VALUE);
        entity.setField474(WRITE_VALUE);
        entity.setField475(WRITE_VALUE);
        entity.setField476(WRITE_VALUE);
        entity.setField477(WRITE_VALUE);
        entity.setField478(WRITE_VALUE);
        entity.setField479(WRITE_VALUE);
        entity.setField480(WRITE_VALUE);
        entity.setField481(WRITE_VALUE);
        entity.setField482(WRITE_VALUE);
        entity.setField483(WRITE_VALUE);
        entity.setField484(WRITE_VALUE);
        entity.setField485(WRITE_VALUE);
        entity.setField486(WRITE_VALUE);
        entity.setField487(WRITE_VALUE);
        entity.setField488(WRITE_VALUE);
        entity.setField489(WRITE_VALUE);
        entity.setField490(WRITE_VALUE);
        entity.setField491(WRITE_VALUE);
        entity.setField492(WRITE_VALUE);
        entity.setField493(WRITE_VALUE);
        entity.setField494(WRITE_VALUE);
        entity.setField495(WRITE_VALUE);
        entity.setField496(WRITE_VALUE);
        entity.setField497(WRITE_VALUE);
        entity.setField498(WRITE_VALUE);
        entity.setField499(WRITE_VALUE);
        entity.setField500(WRITE_VALUE);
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
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker500Benchmark.class.getName()});
    }
}
