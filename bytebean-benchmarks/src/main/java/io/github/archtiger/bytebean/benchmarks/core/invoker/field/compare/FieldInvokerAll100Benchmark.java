package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import com.esotericsoftware.reflectasm.FieldAccess;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.FieldAccessors;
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

/** 100 字段实体批量遍历 get/set 性能对比（JMH PF-001 补充）；结构与 All10 一致。 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldInvokerAll100Benchmark {

    private static final int FIELD_COUNT = 100;

    private Field100Entity instance;
    private Field[] fields;
    private VarHandle[] varHandles;
    private FieldAccess reflectasmAccess;
    private int[] reflectasmIndexes;
    private int[] getterIndexes;
    private int[] setterIndexes;
    private FieldAccessors fieldAccessors;
    private Integer[] writeValues;

    /** 准备全部 field1..field100 的对象、索引、句柄和预装箱写入值。 */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        instance = new Field100Entity();
        fields = new Field[FIELD_COUNT];
        varHandles = new VarHandle[FIELD_COUNT];
        reflectasmIndexes = new int[FIELD_COUNT];
        getterIndexes = new int[FIELD_COUNT];
        setterIndexes = new int[FIELD_COUNT];
        writeValues = new Integer[FIELD_COUNT];

        final Class<Field100Entity> entityClass = Field100Entity.class;
        final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
                entityClass, MethodHandles.lookup());
        reflectasmAccess = FieldAccess.get(entityClass);
        fieldAccessors = Objects.requireNonNull(FieldAccessors.of(entityClass)).value();

        for (int i = 0; i < FIELD_COUNT; i++) {
            final String name = "field" + (i + 1);
            final Field field = entityClass.getField(name);
            fields[i] = field;
            varHandles[i] = lookup.findVarHandle(entityClass, name, field.getType());
            reflectasmIndexes[i] = reflectasmAccess.getIndex(name);
            getterIndexes[i] = fieldAccessors.getterIndexOfField(field);
            setterIndexes[i] = fieldAccessors.setterIndexOfField(field);
            if (reflectasmIndexes[i] < 0 || getterIndexes[i] < 0 || setterIndexes[i] < 0) {
                throw new IllegalStateException("Cannot resolve field indexes: " + name);
            }
            writeValues[i] = i * 200;
            field.set(instance, i * 100);
        }
    }

    /** DIRECT：编译期静态绑定全部 getter/setter，理论下界。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        blackhole.consume(instance.getField1()); instance.setField1(writeValues[0]); blackhole.consume(instance.getField1());
        blackhole.consume(instance.getField2()); instance.setField2(writeValues[1]); blackhole.consume(instance.getField2());
        blackhole.consume(instance.getField3()); instance.setField3(writeValues[2]); blackhole.consume(instance.getField3());
        blackhole.consume(instance.getField4()); instance.setField4(writeValues[3]); blackhole.consume(instance.getField4());
        blackhole.consume(instance.getField5()); instance.setField5(writeValues[4]); blackhole.consume(instance.getField5());
        blackhole.consume(instance.getField6()); instance.setField6(writeValues[5]); blackhole.consume(instance.getField6());
        blackhole.consume(instance.getField7()); instance.setField7(writeValues[6]); blackhole.consume(instance.getField7());
        blackhole.consume(instance.getField8()); instance.setField8(writeValues[7]); blackhole.consume(instance.getField8());
        blackhole.consume(instance.getField9()); instance.setField9(writeValues[8]); blackhole.consume(instance.getField9());
        blackhole.consume(instance.getField10()); instance.setField10(writeValues[9]); blackhole.consume(instance.getField10());
        blackhole.consume(instance.getField11()); instance.setField11(writeValues[10]); blackhole.consume(instance.getField11());
        blackhole.consume(instance.getField12()); instance.setField12(writeValues[11]); blackhole.consume(instance.getField12());
        blackhole.consume(instance.getField13()); instance.setField13(writeValues[12]); blackhole.consume(instance.getField13());
        blackhole.consume(instance.getField14()); instance.setField14(writeValues[13]); blackhole.consume(instance.getField14());
        blackhole.consume(instance.getField15()); instance.setField15(writeValues[14]); blackhole.consume(instance.getField15());
        blackhole.consume(instance.getField16()); instance.setField16(writeValues[15]); blackhole.consume(instance.getField16());
        blackhole.consume(instance.getField17()); instance.setField17(writeValues[16]); blackhole.consume(instance.getField17());
        blackhole.consume(instance.getField18()); instance.setField18(writeValues[17]); blackhole.consume(instance.getField18());
        blackhole.consume(instance.getField19()); instance.setField19(writeValues[18]); blackhole.consume(instance.getField19());
        blackhole.consume(instance.getField20()); instance.setField20(writeValues[19]); blackhole.consume(instance.getField20());
        blackhole.consume(instance.getField21()); instance.setField21(writeValues[20]); blackhole.consume(instance.getField21());
        blackhole.consume(instance.getField22()); instance.setField22(writeValues[21]); blackhole.consume(instance.getField22());
        blackhole.consume(instance.getField23()); instance.setField23(writeValues[22]); blackhole.consume(instance.getField23());
        blackhole.consume(instance.getField24()); instance.setField24(writeValues[23]); blackhole.consume(instance.getField24());
        blackhole.consume(instance.getField25()); instance.setField25(writeValues[24]); blackhole.consume(instance.getField25());
        blackhole.consume(instance.getField26()); instance.setField26(writeValues[25]); blackhole.consume(instance.getField26());
        blackhole.consume(instance.getField27()); instance.setField27(writeValues[26]); blackhole.consume(instance.getField27());
        blackhole.consume(instance.getField28()); instance.setField28(writeValues[27]); blackhole.consume(instance.getField28());
        blackhole.consume(instance.getField29()); instance.setField29(writeValues[28]); blackhole.consume(instance.getField29());
        blackhole.consume(instance.getField30()); instance.setField30(writeValues[29]); blackhole.consume(instance.getField30());
        blackhole.consume(instance.getField31()); instance.setField31(writeValues[30]); blackhole.consume(instance.getField31());
        blackhole.consume(instance.getField32()); instance.setField32(writeValues[31]); blackhole.consume(instance.getField32());
        blackhole.consume(instance.getField33()); instance.setField33(writeValues[32]); blackhole.consume(instance.getField33());
        blackhole.consume(instance.getField34()); instance.setField34(writeValues[33]); blackhole.consume(instance.getField34());
        blackhole.consume(instance.getField35()); instance.setField35(writeValues[34]); blackhole.consume(instance.getField35());
        blackhole.consume(instance.getField36()); instance.setField36(writeValues[35]); blackhole.consume(instance.getField36());
        blackhole.consume(instance.getField37()); instance.setField37(writeValues[36]); blackhole.consume(instance.getField37());
        blackhole.consume(instance.getField38()); instance.setField38(writeValues[37]); blackhole.consume(instance.getField38());
        blackhole.consume(instance.getField39()); instance.setField39(writeValues[38]); blackhole.consume(instance.getField39());
        blackhole.consume(instance.getField40()); instance.setField40(writeValues[39]); blackhole.consume(instance.getField40());
        blackhole.consume(instance.getField41()); instance.setField41(writeValues[40]); blackhole.consume(instance.getField41());
        blackhole.consume(instance.getField42()); instance.setField42(writeValues[41]); blackhole.consume(instance.getField42());
        blackhole.consume(instance.getField43()); instance.setField43(writeValues[42]); blackhole.consume(instance.getField43());
        blackhole.consume(instance.getField44()); instance.setField44(writeValues[43]); blackhole.consume(instance.getField44());
        blackhole.consume(instance.getField45()); instance.setField45(writeValues[44]); blackhole.consume(instance.getField45());
        blackhole.consume(instance.getField46()); instance.setField46(writeValues[45]); blackhole.consume(instance.getField46());
        blackhole.consume(instance.getField47()); instance.setField47(writeValues[46]); blackhole.consume(instance.getField47());
        blackhole.consume(instance.getField48()); instance.setField48(writeValues[47]); blackhole.consume(instance.getField48());
        blackhole.consume(instance.getField49()); instance.setField49(writeValues[48]); blackhole.consume(instance.getField49());
        blackhole.consume(instance.getField50()); instance.setField50(writeValues[49]); blackhole.consume(instance.getField50());
        blackhole.consume(instance.getField51()); instance.setField51(writeValues[50]); blackhole.consume(instance.getField51());
        blackhole.consume(instance.getField52()); instance.setField52(writeValues[51]); blackhole.consume(instance.getField52());
        blackhole.consume(instance.getField53()); instance.setField53(writeValues[52]); blackhole.consume(instance.getField53());
        blackhole.consume(instance.getField54()); instance.setField54(writeValues[53]); blackhole.consume(instance.getField54());
        blackhole.consume(instance.getField55()); instance.setField55(writeValues[54]); blackhole.consume(instance.getField55());
        blackhole.consume(instance.getField56()); instance.setField56(writeValues[55]); blackhole.consume(instance.getField56());
        blackhole.consume(instance.getField57()); instance.setField57(writeValues[56]); blackhole.consume(instance.getField57());
        blackhole.consume(instance.getField58()); instance.setField58(writeValues[57]); blackhole.consume(instance.getField58());
        blackhole.consume(instance.getField59()); instance.setField59(writeValues[58]); blackhole.consume(instance.getField59());
        blackhole.consume(instance.getField60()); instance.setField60(writeValues[59]); blackhole.consume(instance.getField60());
        blackhole.consume(instance.getField61()); instance.setField61(writeValues[60]); blackhole.consume(instance.getField61());
        blackhole.consume(instance.getField62()); instance.setField62(writeValues[61]); blackhole.consume(instance.getField62());
        blackhole.consume(instance.getField63()); instance.setField63(writeValues[62]); blackhole.consume(instance.getField63());
        blackhole.consume(instance.getField64()); instance.setField64(writeValues[63]); blackhole.consume(instance.getField64());
        blackhole.consume(instance.getField65()); instance.setField65(writeValues[64]); blackhole.consume(instance.getField65());
        blackhole.consume(instance.getField66()); instance.setField66(writeValues[65]); blackhole.consume(instance.getField66());
        blackhole.consume(instance.getField67()); instance.setField67(writeValues[66]); blackhole.consume(instance.getField67());
        blackhole.consume(instance.getField68()); instance.setField68(writeValues[67]); blackhole.consume(instance.getField68());
        blackhole.consume(instance.getField69()); instance.setField69(writeValues[68]); blackhole.consume(instance.getField69());
        blackhole.consume(instance.getField70()); instance.setField70(writeValues[69]); blackhole.consume(instance.getField70());
        blackhole.consume(instance.getField71()); instance.setField71(writeValues[70]); blackhole.consume(instance.getField71());
        blackhole.consume(instance.getField72()); instance.setField72(writeValues[71]); blackhole.consume(instance.getField72());
        blackhole.consume(instance.getField73()); instance.setField73(writeValues[72]); blackhole.consume(instance.getField73());
        blackhole.consume(instance.getField74()); instance.setField74(writeValues[73]); blackhole.consume(instance.getField74());
        blackhole.consume(instance.getField75()); instance.setField75(writeValues[74]); blackhole.consume(instance.getField75());
        blackhole.consume(instance.getField76()); instance.setField76(writeValues[75]); blackhole.consume(instance.getField76());
        blackhole.consume(instance.getField77()); instance.setField77(writeValues[76]); blackhole.consume(instance.getField77());
        blackhole.consume(instance.getField78()); instance.setField78(writeValues[77]); blackhole.consume(instance.getField78());
        blackhole.consume(instance.getField79()); instance.setField79(writeValues[78]); blackhole.consume(instance.getField79());
        blackhole.consume(instance.getField80()); instance.setField80(writeValues[79]); blackhole.consume(instance.getField80());
        blackhole.consume(instance.getField81()); instance.setField81(writeValues[80]); blackhole.consume(instance.getField81());
        blackhole.consume(instance.getField82()); instance.setField82(writeValues[81]); blackhole.consume(instance.getField82());
        blackhole.consume(instance.getField83()); instance.setField83(writeValues[82]); blackhole.consume(instance.getField83());
        blackhole.consume(instance.getField84()); instance.setField84(writeValues[83]); blackhole.consume(instance.getField84());
        blackhole.consume(instance.getField85()); instance.setField85(writeValues[84]); blackhole.consume(instance.getField85());
        blackhole.consume(instance.getField86()); instance.setField86(writeValues[85]); blackhole.consume(instance.getField86());
        blackhole.consume(instance.getField87()); instance.setField87(writeValues[86]); blackhole.consume(instance.getField87());
        blackhole.consume(instance.getField88()); instance.setField88(writeValues[87]); blackhole.consume(instance.getField88());
        blackhole.consume(instance.getField89()); instance.setField89(writeValues[88]); blackhole.consume(instance.getField89());
        blackhole.consume(instance.getField90()); instance.setField90(writeValues[89]); blackhole.consume(instance.getField90());
        blackhole.consume(instance.getField91()); instance.setField91(writeValues[90]); blackhole.consume(instance.getField91());
        blackhole.consume(instance.getField92()); instance.setField92(writeValues[91]); blackhole.consume(instance.getField92());
        blackhole.consume(instance.getField93()); instance.setField93(writeValues[92]); blackhole.consume(instance.getField93());
        blackhole.consume(instance.getField94()); instance.setField94(writeValues[93]); blackhole.consume(instance.getField94());
        blackhole.consume(instance.getField95()); instance.setField95(writeValues[94]); blackhole.consume(instance.getField95());
        blackhole.consume(instance.getField96()); instance.setField96(writeValues[95]); blackhole.consume(instance.getField96());
        blackhole.consume(instance.getField97()); instance.setField97(writeValues[96]); blackhole.consume(instance.getField97());
        blackhole.consume(instance.getField98()); instance.setField98(writeValues[97]); blackhole.consume(instance.getField98());
        blackhole.consume(instance.getField99()); instance.setField99(writeValues[98]); blackhole.consume(instance.getField99());
        blackhole.consume(instance.getField100()); instance.setField100(writeValues[99]); blackhole.consume(instance.getField100());
    }

    @Benchmark
    public void varHandle(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            VarHandle handle = varHandles[i];
            blackhole.consume(handle.get(instance));
            handle.set(instance, writeValues[i]);
            blackhole.consume(handle.get(instance));
        }
    }

    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        for (int i = 0; i < FIELD_COUNT; i++) {
            Field field = fields[i];
            blackhole.consume(field.get(instance));
            field.set(instance, writeValues[i]);
            blackhole.consume(field.get(instance));
        }
    }

    @Benchmark
    public void reflectasm(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            int index = reflectasmIndexes[i];
            blackhole.consume(reflectasmAccess.get(instance, index));
            reflectasmAccess.set(instance, index, writeValues[i]);
            blackhole.consume(reflectasmAccess.get(instance, index));
        }
    }

    @Benchmark
    public void byteBean(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(fieldAccessors.get(getterIndexes[i], instance));
            fieldAccessors.set(setterIndexes[i], instance, writeValues[i]);
            blackhole.consume(fieldAccessors.get(getterIndexes[i], instance));
        }
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvokerAll100Benchmark.class.getName()});
    }
}
