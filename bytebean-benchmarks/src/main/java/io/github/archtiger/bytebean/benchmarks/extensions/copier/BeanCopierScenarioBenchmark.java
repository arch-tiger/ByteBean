package io.github.archtiger.bytebean.benchmarks.extensions.copier;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field10Entity;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.extensions.copier.BeanCopier;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * DTO 就地复制场景基准（JMH 用例 PF-007）。
 * <p>
 * 三类方式横向对比：DIRECT（手工逐项 getter / setter 复制，理论下界）、REFLECT（传统反射逐项复制）、
 * BEANCOPIER（{@link BeanCopier#copyInto}）。三类路径共用同一源实例、同一目标实例与同一批字段，
 * 写后统一用预解析 VarHandle 回读全部目标字段交给 Blackhole。
 * <p>
 * 本基准只测预热后的缓存命中路径；机制级微基准（PF-001 ~ PF-003、PF-008、PF-009）只用于归因，不用于推断业务吞吐。
 * 用例定义与判定标准见 {@code docs/extensions/性能基准/BeanCopier场景JMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class BeanCopierScenarioBenchmark {

    /** 字段数 N，与 core 机制级基准共用规模点。 */
    @Param({"10", "100"})
    public int fieldCount;

    /** 源实例与目标实例，所有路径共用。 */
    private Object source;
    private Object target;

    /** 反射路径预解析的 getter / setter。 */
    private Method[] getters;
    private Method[] setters;

    /** 目标字段的公共回读句柄，所有路径共用。 */
    private VarHandle[] readBackHandles;

    /**
     * 一次性准备源 / 目标实例、反射方法对象与回读句柄。
     *
     * @throws ReflectiveOperationException 方法或字段解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        final Class<?> entityClass = fieldCount == 10 ? Field10Entity.class : Field100Entity.class;
        source = entityClass.getDeclaredConstructor().newInstance();
        target = entityClass.getDeclaredConstructor().newInstance();

        getters = new Method[fieldCount];
        setters = new Method[fieldCount];
        readBackHandles = new VarHandle[fieldCount];
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(
                entityClass, MethodHandles.lookup());
        for (int i = 0; i < fieldCount; i++) {
            final String fieldName = "field" + (i + 1);
            final String suffix = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            getters[i] = entityClass.getMethod("get" + suffix);
            setters[i] = entityClass.getMethod("set" + suffix, Integer.class);
            readBackHandles[i] = entityLookup.findVarHandle(entityClass, fieldName, Integer.class);
            readBackHandles[i].set(source, i + 1);
            readBackHandles[i].set(target, -1);
        }
    }

    /**
     * 读回全部目标字段交给 Blackhole，保证三条路径承担相同的状态消费开销。
     *
     * @param blackhole 消费目标字段当前值
     */
    private void consumeTargetFields(Blackhole blackhole) {
        for (VarHandle handle : readBackHandles) {
            blackhole.consume(handle.get(target));
        }
    }

    /** PF-007-01：手工逐项复制，理论下界。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        if (fieldCount == 10) {
            copyDirect10((Field10Entity) source, (Field10Entity) target);
        } else {
            copyDirect100((Field100Entity) source, (Field100Entity) target);
        }
        consumeTargetFields(blackhole);
    }

    /** PF-007-02：传统反射逐项复制。 */
    @Benchmark
    public void reflect(Blackhole blackhole) throws ReflectiveOperationException {
        for (int i = 0; i < fieldCount; i++) {
            setters[i].invoke(target, getters[i].invoke(source));
        }
        consumeTargetFields(blackhole);
    }

    /** PF-007-03：BeanCopier 就地复制。 */
    @Benchmark
    public void beanCopier(Blackhole blackhole) {
        BeanCopier.copyInto(source, target);
        consumeTargetFields(blackhole);
    }

    /** 10 字段直接复制，按字段逐条静态绑定。 */
    private static void copyDirect10(Field10Entity source, Field10Entity target) {
        target.setField1(source.getField1());
        target.setField2(source.getField2());
        target.setField3(source.getField3());
        target.setField4(source.getField4());
        target.setField5(source.getField5());
        target.setField6(source.getField6());
        target.setField7(source.getField7());
        target.setField8(source.getField8());
        target.setField9(source.getField9());
        target.setField10(source.getField10());
    }

    /** 100 字段直接复制，按字段逐条静态绑定。 */
    private static void copyDirect100(Field100Entity source, Field100Entity target) {
        target.setField1(source.getField1());
        target.setField2(source.getField2());
        target.setField3(source.getField3());
        target.setField4(source.getField4());
        target.setField5(source.getField5());
        target.setField6(source.getField6());
        target.setField7(source.getField7());
        target.setField8(source.getField8());
        target.setField9(source.getField9());
        target.setField10(source.getField10());
        target.setField11(source.getField11());
        target.setField12(source.getField12());
        target.setField13(source.getField13());
        target.setField14(source.getField14());
        target.setField15(source.getField15());
        target.setField16(source.getField16());
        target.setField17(source.getField17());
        target.setField18(source.getField18());
        target.setField19(source.getField19());
        target.setField20(source.getField20());
        target.setField21(source.getField21());
        target.setField22(source.getField22());
        target.setField23(source.getField23());
        target.setField24(source.getField24());
        target.setField25(source.getField25());
        target.setField26(source.getField26());
        target.setField27(source.getField27());
        target.setField28(source.getField28());
        target.setField29(source.getField29());
        target.setField30(source.getField30());
        target.setField31(source.getField31());
        target.setField32(source.getField32());
        target.setField33(source.getField33());
        target.setField34(source.getField34());
        target.setField35(source.getField35());
        target.setField36(source.getField36());
        target.setField37(source.getField37());
        target.setField38(source.getField38());
        target.setField39(source.getField39());
        target.setField40(source.getField40());
        target.setField41(source.getField41());
        target.setField42(source.getField42());
        target.setField43(source.getField43());
        target.setField44(source.getField44());
        target.setField45(source.getField45());
        target.setField46(source.getField46());
        target.setField47(source.getField47());
        target.setField48(source.getField48());
        target.setField49(source.getField49());
        target.setField50(source.getField50());
        target.setField51(source.getField51());
        target.setField52(source.getField52());
        target.setField53(source.getField53());
        target.setField54(source.getField54());
        target.setField55(source.getField55());
        target.setField56(source.getField56());
        target.setField57(source.getField57());
        target.setField58(source.getField58());
        target.setField59(source.getField59());
        target.setField60(source.getField60());
        target.setField61(source.getField61());
        target.setField62(source.getField62());
        target.setField63(source.getField63());
        target.setField64(source.getField64());
        target.setField65(source.getField65());
        target.setField66(source.getField66());
        target.setField67(source.getField67());
        target.setField68(source.getField68());
        target.setField69(source.getField69());
        target.setField70(source.getField70());
        target.setField71(source.getField71());
        target.setField72(source.getField72());
        target.setField73(source.getField73());
        target.setField74(source.getField74());
        target.setField75(source.getField75());
        target.setField76(source.getField76());
        target.setField77(source.getField77());
        target.setField78(source.getField78());
        target.setField79(source.getField79());
        target.setField80(source.getField80());
        target.setField81(source.getField81());
        target.setField82(source.getField82());
        target.setField83(source.getField83());
        target.setField84(source.getField84());
        target.setField85(source.getField85());
        target.setField86(source.getField86());
        target.setField87(source.getField87());
        target.setField88(source.getField88());
        target.setField89(source.getField89());
        target.setField90(source.getField90());
        target.setField91(source.getField91());
        target.setField92(source.getField92());
        target.setField93(source.getField93());
        target.setField94(source.getField94());
        target.setField95(source.getField95());
        target.setField96(source.getField96());
        target.setField97(source.getField97());
        target.setField98(source.getField98());
        target.setField99(source.getField99());
        target.setField100(source.getField100());
    }

    /** 以完整类名运行该基准，避免与其他基准互相干扰。 */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{BeanCopierScenarioBenchmark.class.getName()});
    }
}
