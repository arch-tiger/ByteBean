package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field30Entity;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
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
import java.util.concurrent.TimeUnit;

/**
 * 批量 getter / setter 调用性能基准（PF-002，N=30）。
 * <p>
 * 按用例登记只覆盖 DIRECT / REFLECT / METHODHANDLE / BYTEBEAN；setter 后统一用 VarHandle 回读。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvoker30Benchmark {

    private static final int FIELD_COUNT = 30;
    private static final Integer WRITE_VALUE = 100;
    private static final Object[] NO_ARGS = new Object[0];
    private static final Object[] SETTER_ARGS = {WRITE_VALUE};

    private Field30Entity entity;
    private Method[] getters;
    private Method[] setters;
    private MethodHandle[] getterHandles;
    private MethodHandle[] setterHandles;
    private VarHandle[] fieldVarHandles;
    private MethodAccessors methodAccessors;
    private int[] getterIndexes;
    private int[] setterIndexes;

    /** ByteBean 基础 invoker 直调：与聚合层同一缓存单例。 */
    private MethodInvoker rawMethodInvoker;

    /** 准备全部方法、句柄、统一索引、字段回读句柄和初始状态。 */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new Field30Entity();
        getters = new Method[FIELD_COUNT];
        setters = new Method[FIELD_COUNT];
        getterHandles = new MethodHandle[FIELD_COUNT];
        setterHandles = new MethodHandle[FIELD_COUNT];
        fieldVarHandles = new VarHandle[FIELD_COUNT];
        getterIndexes = new int[FIELD_COUNT];
        setterIndexes = new int[FIELD_COUNT];

        final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
                Field30Entity.class, MethodHandles.lookup());
        methodAccessors = MethodAccessors.of(Field30Entity.class).orElseThrow();

        for (int i = 0; i < FIELD_COUNT; i++) {
            final int number = i + 1;
            final String fieldName = "field" + number;
            final String getterName = "getField" + number;
            final String setterName = "setField" + number;

            getters[i] = Field30Entity.class.getMethod(getterName);
            setters[i] = Field30Entity.class.getMethod(setterName, Integer.class);
            getterHandles[i] = lookup.unreflect(getters[i])
                    .asType(MethodType.methodType(Object.class, Field30Entity.class));
            setterHandles[i] = lookup.unreflect(setters[i])
                    .asType(MethodType.methodType(void.class, Field30Entity.class, Object.class));
            fieldVarHandles[i] = lookup.findVarHandle(Field30Entity.class, fieldName, Integer.class);
            fieldVarHandles[i].set(entity, WRITE_VALUE);

            getterIndexes[i] = methodAccessors.indexOfMethod(getters[i]);
            setterIndexes[i] = methodAccessors.indexOfMethod(setters[i]);
            if (getterIndexes[i] < 0 || setterIndexes[i] < 0) {
                throw new IllegalStateException("Cannot find getter/setter index: " + fieldName);
            }
        }
    }

    private void consumeAllFields(Blackhole blackhole) {
        for (VarHandle handle : fieldVarHandles) {
            blackhole.consume(handle.get(entity));
        }
    }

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
    }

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
        consumeAllFields(blackhole);
    }

    @Benchmark
    public void reflectGet(Blackhole blackhole) throws Exception {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(getters[i].invoke(entity, NO_ARGS));
        }
    }

    @Benchmark
    public void reflectSet(Blackhole blackhole) throws Exception {
        for (int i = 0; i < FIELD_COUNT; i++) {
            setters[i].invoke(entity, SETTER_ARGS);
        }
        consumeAllFields(blackhole);
    }

    @Benchmark
    public void methodHandleGet(Blackhole blackhole) throws Throwable {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(getterHandles[i].invokeExact(entity));
        }
    }

    @Benchmark
    public void methodHandleSet(Blackhole blackhole) throws Throwable {
        for (int i = 0; i < FIELD_COUNT; i++) {
            setterHandles[i].invokeExact(entity, (Object) WRITE_VALUE);
        }
        consumeAllFields(blackhole);
    }

    @Benchmark
    public void byteBeanGet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            blackhole.consume(methodAccessors.invoke0(getterIndexes[i], entity));
        }
    }

    @Benchmark
    public void byteBeanSet(Blackhole blackhole) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            methodAccessors.invoke1(setterIndexes[i], entity, WRITE_VALUE);
        }
        consumeAllFields(blackhole);
    }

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
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker30Benchmark.class.getName()});
    }
}
