package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import com.esotericsoftware.reflectasm.MethodAccess;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.MethodAccessors;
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
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 五参数方法调用性能基准（JMH 用例 PF-002-08，规模 N = 100）。
 * <p>
 * 五类方式横向对比：DIRECT（编译期静态绑定，理论下界）、REFLECT（Method.invoke）、
 * METHODHANDLE（invokeExact）、REFLECTASM（MethodAccess）、BYTEBEAN（MethodAccessors）。
 * 被测方法固定为 {@code Field100Entity#setFiveFields}，写入 field1~field5；五条路径共用同一
 * {@code Object[]} 入参，写后统一用预解析 VarHandle 回读五个字段交给 Blackhole。
 * <p>
 * 一次基准调用只触发一次方法调用，与 PF-002 主规模基准的「每次调用遍历全部成员」口径一致；
 * 用例定义与判定标准见 {@code docs/core/性能基准/MethodInvokerJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvoker100ManyParameterBenchmark {

    /** 五条路径共用的入参，只在类初始化时装箱一次。 */
    private static final Object[] ARGUMENTS = {1, 2, 3, 4, 5};

    /** 被测方法名与参数类型，五条路径按同一签名定位。 */
    private static final String METHOD_NAME = "setFiveFields";
    private static final Class<?>[] PARAMETER_TYPES = {
            Integer.class, Integer.class, Integer.class, Integer.class, Integer.class
    };

    /** 五条路径共用的实体实例。 */
    private Field100Entity entity;

    /** 预热后的反射方法对象。 */
    private Method reflectionSetter;

    /** 预热后的 MethodHandle，入参统一为 Object，调用点无需按字段类型分支。 */
    private MethodHandle methodHandleSetter;

    /** ReflectASM 方法访问器与索引。 */
    private MethodAccess reflectasmMethodAccess;
    private int reflectasmSetterIndex;

    /** ByteBean 方法访问器与索引。 */
    private MethodAccessors methodAccessors;
    private int byteBeanSetterIndex;

    /** 五个被写入字段的公共回读句柄，所有路径共用。 */
    private VarHandle[] readBackHandles;

    /**
     * 一次性准备实体、方法对象、句柄、索引与回读句柄，基准方法内不做准备工作。
     *
     * @throws Throwable 方法或句柄解析失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        final Class<?> entityClass = Field100Entity.class;
        entity = new Field100Entity();

        reflectionSetter = entityClass.getMethod(METHOD_NAME, PARAMETER_TYPES);
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        methodHandleSetter = lookup.unreflect(reflectionSetter).asType(
                MethodType.methodType(void.class, entityClass,
                        Object.class, Object.class, Object.class, Object.class, Object.class));

        reflectasmMethodAccess = MethodAccess.get(entityClass);
        reflectasmSetterIndex = reflectasmMethodAccess.getIndex(METHOD_NAME, PARAMETER_TYPES);
        if (reflectasmSetterIndex < 0) {
            throw new IllegalStateException("Cannot find ReflectASM setter: " + METHOD_NAME);
        }

        methodAccessors = Objects.requireNonNull(MethodAccessors.of(entityClass)).value();
        byteBeanSetterIndex = methodAccessors.indexOfNameAndParams(METHOD_NAME, PARAMETER_TYPES);
        if (byteBeanSetterIndex < 0) {
            throw new IllegalStateException("Cannot find ByteBean setter: " + METHOD_NAME);
        }

        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        readBackHandles = new VarHandle[ARGUMENTS.length];
        for (int i = 0; i < ARGUMENTS.length; i++) {
            readBackHandles[i] = entityLookup.findVarHandle(entityClass, "field" + (i + 1), Integer.class);
            readBackHandles[i].set(entity, ARGUMENTS[i]);
        }
    }

    /**
     * 读回五个被写入字段交给 Blackhole，保证五条路径承担相同的状态消费开销。
     *
     * @param blackhole 消费字段当前值
     */
    private void consumeWrittenFields(Blackhole blackhole) {
        for (VarHandle handle : readBackHandles) {
            blackhole.consume(handle.get(entity));
        }
    }

    /** PF-002-08：直接调用，理论下界。 */
    @Benchmark
    public void directSet(Blackhole blackhole) {
        entity.setFiveFields((Integer) ARGUMENTS[0], (Integer) ARGUMENTS[1], (Integer) ARGUMENTS[2],
                (Integer) ARGUMENTS[3], (Integer) ARGUMENTS[4]);
        consumeWrittenFields(blackhole);
    }

    /** PF-002-08：传统反射调用，复用预分配参数数组。 */
    @Benchmark
    public void reflectSet(Blackhole blackhole) throws Exception {
        reflectionSetter.invoke(entity, ARGUMENTS);
        consumeWrittenFields(blackhole);
    }

    /** PF-002-08：MethodHandle 精确调用。 */
    @Benchmark
    public void methodHandleSet(Blackhole blackhole) throws Throwable {
        methodHandleSetter.invokeExact(entity, ARGUMENTS[0], ARGUMENTS[1], ARGUMENTS[2],
                ARGUMENTS[3], ARGUMENTS[4]);
        consumeWrittenFields(blackhole);
    }

    /** PF-002-08：ReflectASM 按索引调用。 */
    @Benchmark
    public void reflectasmSet(Blackhole blackhole) {
        reflectasmMethodAccess.invoke(entity, reflectasmSetterIndex, ARGUMENTS);
        consumeWrittenFields(blackhole);
    }

    /** PF-002-08：ByteBean MethodAccessors 按索引调用。 */
    @Benchmark
    public void byteBeanSet(Blackhole blackhole) {
        methodAccessors.invoke5(byteBeanSetterIndex, entity, ARGUMENTS[0], ARGUMENTS[1],
                ARGUMENTS[2], ARGUMENTS[3], ARGUMENTS[4]);
        consumeWrittenFields(blackhole);
    }

    /** 以完整类名运行该基准，避免与其他基准互相干扰。 */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker100ManyParameterBenchmark.class.getName()});
    }
}
