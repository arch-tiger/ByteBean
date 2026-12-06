package com.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import cn.hutool.core.util.ReflectUtil;
import com.esotericsoftware.reflectasm.MethodAccess;
import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.benchmarks.core.fixtures.BenchmarkEntityFactory;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.reflect.Method;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * MethodInvoker性能测试 - 100字段5参数版本
 * 所有方法都测试5参数，对比5种方式的性能
 * 所有字段均为对象类型（Integer）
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

    private static final int TEST_COUNT = 100;

    private Object entity;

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
        // 被测实体按规模动态生成，五参数方法由工厂保证存在
        final Class<?> entityClass = BenchmarkEntityFactory.fieldEntityClass(TEST_COUNT);
        entity = entityClass.getDeclaredConstructor().newInstance();

        // 初始化 MethodHandle
        MethodHandles.Lookup lookup = MethodHandles.lookup();

        // 使用5参数方法进行测试
        String methodName = "setFiveFields";

        // 获取反射方法 - 参数类型为 5个 Integer.class
        reflectionSetter = entityClass.getMethod(methodName,
            Integer.class, Integer.class, Integer.class, Integer.class, Integer.class);

        // 获取 MethodHandle
        // 接收者适配为 Object，invokeExact 调用点与动态实体类型解耦
        methodHandleSetter = lookup.unreflect(reflectionSetter).asType(
                MethodType.methodType(void.class, Object.class,
                        Integer.class, Integer.class, Integer.class, Integer.class, Integer.class));

        // 获取 ReflectASM 索引 - 参数类型为 5个 Integer.class
        reflectasmMethodAccess = MethodAccess.get(entityClass);
        reflectasmSetterIndex = reflectasmMethodAccess.getIndex(methodName,
            Integer.class, Integer.class, Integer.class, Integer.class, Integer.class);

        // 获取 MethodInvokerFactory 索引 - 参数类型为 5个 Integer.class
        methodAccessors = Objects.requireNonNull(MethodAccessors.of(entityClass)).value();
        methodInvokerHelperSetterIndex = methodAccessors.getMethodIndex(methodName,
            Integer.class, Integer.class, Integer.class, Integer.class, Integer.class);

        // 获取 Hutool ReflectUtil 方法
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
