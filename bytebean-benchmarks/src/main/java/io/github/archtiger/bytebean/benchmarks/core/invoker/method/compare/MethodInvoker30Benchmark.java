package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field30Entity;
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
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 批量 getter / setter 调用性能基准（JMH PF-002，规模 N = 30）。
 * <p>
 * 遍历全部 30 个 getter + 30 个 setter，五种访问方式：DIRECT / REFLECT / METHODHANDLE / REFLECTASM / BYTEBEAN。
 * 与 MethodInvoker50Benchmark 同构，仅规模不同。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvoker30Benchmark {

    /** 被测实体的字段数。 */
    private static final int FIELD_COUNT = 30;

    /** 基准实例。 */
    private Field30Entity entity;

    /** 全部 30 个 getter 的反射方法（getField1..getField30）。 */
    private Method[] getters;

    /** 全部 30 个 setter 的反射方法（setField1..setField30）。 */
    private Method[] setters;

    /** 全部 30 个 getter 的 MethodHandle。 */
    private MethodHandle[] getterHandles;

    /** 全部 30 个 setter 的 MethodHandle。 */
    private MethodHandle[] setterHandles;

    /** ByteBean 聚合方法访问器。 */
    private MethodAccessors methodAccessors;

    /** 全部 getter 在 ByteBean 中的索引。 */
    private int[] getterIndexes;

    /** 全部 setter 在 ByteBean 中的索引。 */
    private int[] setterIndexes;

    /** 一次性准备全部反射对象、MethodHandle 与 ByteBean 索引。 */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new Field30Entity();
        final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(Field30Entity.class, MethodHandles.lookup());
        methodAccessors = Objects.requireNonNull(MethodAccessors.of(Field30Entity.class)).value();

        getters = new Method[FIELD_COUNT];
        setters = new Method[FIELD_COUNT];
        getterHandles = new MethodHandle[FIELD_COUNT];
        setterHandles = new MethodHandle[FIELD_COUNT];
        getterIndexes = new int[FIELD_COUNT];
        setterIndexes = new int[FIELD_COUNT];

        for (int i = 0; i < FIELD_COUNT; i++) {
            final String fieldName = "field" + (i + 1);
            final String getterName = "getField" + (i + 1);
            final String setterName = "setField" + (i + 1);

            getters[i] = Field30Entity.class.getMethod(getterName);
            setters[i] = Field30Entity.class.getMethod(setterName, Integer.class);
            getters[i].setAccessible(true);
            setters[i].setAccessible(true);

            getterHandles[i] = lookup.findVirtual(Field30Entity.class, getterName,
                    MethodType.methodType(Integer.class));
            setterHandles[i] = lookup.findVirtual(Field30Entity.class, setterName,
                    MethodType.methodType(void.class, Integer.class));

            getterIndexes[i] = methodAccessors.indexOfMethod(getters[i]);
            setterIndexes[i] = methodAccessors.indexOfMethod(setters[i]);
        }
    }

    // ===================== DIRECT =====================

    /** DIRECT：硬编码全部 30 个 getter 的连续调用，再硬编码全部 30 个 setter。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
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

        entity.setField1(100);
        entity.setField2(100);
        entity.setField3(100);
        entity.setField4(100);
        entity.setField5(100);
        entity.setField6(100);
        entity.setField7(100);
        entity.setField8(100);
        entity.setField9(100);
        entity.setField10(100);
        entity.setField11(100);
        entity.setField12(100);
        entity.setField13(100);
        entity.setField14(100);
        entity.setField15(100);
        entity.setField16(100);
        entity.setField17(100);
        entity.setField18(100);
        entity.setField19(100);
        entity.setField20(100);
        entity.setField21(100);
        entity.setField22(100);
        entity.setField23(100);
        entity.setField24(100);
        entity.setField25(100);
        entity.setField26(100);
        entity.setField27(100);
        entity.setField28(100);
        entity.setField29(100);
        entity.setField30(100);
    }

    // ===================== REFLECT =====================

    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(getters[i].invoke(entity));
        }
        for (int i = 0; i < FIELD_COUNT; i++) {
            setters[i].invoke(entity, 100);
        }
    }

    // ===================== METHODHANDLE =====================

    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(getterHandles[i].invokeExact(entity));
        }
        for (int i = 0; i < FIELD_COUNT; i++) {
            setterHandles[i].invokeExact(entity, 100);
        }
    }

    // ===================== BYTEBEAN =====================

    @Benchmark
    public void byteBean(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(methodAccessors.invoke(getterIndexes[i], entity));
        }
        for (int i = 0; i < FIELD_COUNT; i++) {
            methodAccessors.invoke(setterIndexes[i], entity, 100);
        }
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker30Benchmark.class.getName()});
    }
}
