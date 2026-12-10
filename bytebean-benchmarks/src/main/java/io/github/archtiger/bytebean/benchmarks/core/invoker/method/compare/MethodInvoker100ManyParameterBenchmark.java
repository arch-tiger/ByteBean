package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import cn.hutool.core.util.ReflectUtil;
import com.esotericsoftware.reflectasm.MethodAccess;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.reflect.Method;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 五参数方法调用性能基准（JMH 用例 PF-002 的多参数代表点，规模 N = 100）。
 * <p>
 * 对比 MethodHandle、传统反射、ReflectASM、ByteBean MethodAccessors 与 Hutool 五种方式，
 * 被测方法固定为手写夹具 {@code Field100Entity#setFiveFields}，所有字段均为 {@code Integer}。
 *
 * @author ZIJIDELU
 * @datetime 2026/1/16
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@State(Scope.Benchmark)
public class MethodInvoker100ManyParameterBenchmark {

    /** 每轮基准内重复调用次数，与夹具字段数一致。 */
    private static final int TEST_COUNT = 100;

    private Field100Entity entity;

    // ========== MethodHandle ==========
    private MethodHandle methodHandleSetter;

    // ========== Reflection ==========
    private Method reflectionSetter;

    // ========== ReflectASM ==========
    private MethodAccess reflectasmMethodAccess;
    private int reflectasmSetterIndex;

    // ========== MethodInvokerFactory ==========
    private MethodAccessors methodAccessors;
    private int methodInvokerHelperSetterIndex;

    // ========== Hutool ReflectUtil ==========
    private Method hutoolSetter;

    private static final Integer V1 = 1;
    private static final Integer V2 = 2;
    private static final Integer V3 = 3;
    private static final Integer V4 = 4;
    private static final Integer V5 = 5;

    @Setup(Level.Trial)
    public void setup() throws Throwable {
        // 五参数方法由手写夹具 Field100Entity 直接提供
        final Class<?> entityClass = Field100Entity.class;
        entity = new Field100Entity();

        // 初始化 MethodHandle
        MethodHandles.Lookup lookup = MethodHandles.lookup();

        String methodName = "setFiveFields";

        reflectionSetter = entityClass.getMethod(methodName,
            Integer.class, Integer.class, Integer.class, Integer.class, Integer.class);

        // 接收者必须绑定实体具体类型，与调用点 entity 的静态类型精确匹配
        methodHandleSetter = lookup.unreflect(reflectionSetter).asType(
                MethodType.methodType(void.class, entityClass,
                        Integer.class, Integer.class, Integer.class, Integer.class, Integer.class));

        reflectasmMethodAccess = MethodAccess.get(entityClass);
        reflectasmSetterIndex = reflectasmMethodAccess.getIndex(methodName,
            Integer.class, Integer.class, Integer.class, Integer.class, Integer.class);

        methodAccessors = Objects.requireNonNull(MethodAccessors.of(entityClass)).value();
        methodInvokerHelperSetterIndex = methodAccessors.getMethodIndexByNameAndParamTypes(methodName,
            Integer.class, Integer.class, Integer.class, Integer.class, Integer.class);

        hutoolSetter = reflectionSetter;
    }

    // ==================== MethodHandle ====================

    @Benchmark
    public void test_MethodHandle_Setter(Blackhole bh) throws Throwable   {
        for (int i = 0; i < TEST_COUNT; i++) {
            methodHandleSetter.invokeExact(entity, V1, V2, V3, V4, V5);
        }
        bh.consume(entity);
    }

    // ==================== Reflection ====================

    @Benchmark
    public void test_Reflection_Setter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            reflectionSetter.invoke(entity, V1, V2, V3, V4, V5);
        }
        bh.consume(entity);
    }

    // ==================== ReflectASM ====================

    @Benchmark
    public void test_ReflectASM_Setter(Blackhole bh) {
        for (int i = 0; i < TEST_COUNT; i++) {
            reflectasmMethodAccess.invoke(entity, reflectasmSetterIndex, V1, V2, V3, V4, V5);
        }
        bh.consume(entity);
    }

    // ==================== MethodInvokerFactory ====================

    @Benchmark
    public void test_MethodInvokerHelper_Setter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            methodAccessors.invoke5(methodInvokerHelperSetterIndex, entity, V1, V2, V3, V4, V5);
        }
        bh.consume(entity);
    }

    // ==================== Hutool ReflectUtil ====================

    @Benchmark
    public void test_Hutool_Setter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            ReflectUtil.invoke(entity, hutoolSetter, V1, V2, V3, V4, V5);
        }
        bh.consume(entity);
    }

    @TearDown(Level.Trial)
    public void tearDown() {
        entity = null;

        // MethodHandle
        methodHandleSetter = null;

        // Reflection
        reflectionSetter = null;

        // ReflectASM
        reflectasmMethodAccess = null;

        // MethodInvokerFactory
        methodAccessors = null;

        // Hutool ReflectUtil
        hutoolSetter = null;
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker100ManyParameterBenchmark.class.getName()});
    }
}
