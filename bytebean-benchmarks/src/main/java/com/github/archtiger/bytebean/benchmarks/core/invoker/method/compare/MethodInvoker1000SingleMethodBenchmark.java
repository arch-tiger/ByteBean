package com.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import cn.hutool.core.util.ReflectUtil;
import com.esotericsoftware.reflectasm.MethodAccess;
import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.benchmarks.core.fixtures.BenchmarkEntityFactory;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * MethodInvoker性能测试 - 1000字段版本
 * 只测试 getter 和 setter 调用，对比5种方式的性能
 * 所有字段均为对象类型（Integer）
 *
 * @author ZIJIDELU
 * @datetime 2026/1/15
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvoker1000SingleMethodBenchmark {

    private static final int TEST_COUNT = 100;
    
    private Object entity;

    // ========== MethodHandle ==========
    private List<MethodHandle> methodHandleGetters;
    private List<MethodHandle> methodHandleSetters;
    
    // ========== Reflection ==========
    private List<Method> reflectionGetters;
    private List<Method> reflectionSetters;
    
    // ========== ReflectASM ==========
    private MethodAccess reflectasmMethodAccess;
    private List<Integer> reflectasmGetterIndexes;
    private List<Integer> reflectasmSetterIndexes;
    
    // ========== MethodInvokerFactory ==========
    private MethodAccessors methodAccessors;
    private List<Integer> methodInvokerHelperGetterIndexes;
    private List<Integer> methodInvokerHelperSetterIndexes;
    
    // ========== Hutool ReflectUtil ==========
    private List<Method> hutoolGetters;
    private List<Method> hutoolSetters;
    
    private Integer testValue = 100;
    
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        // 被测实体按规模动态生成，getter/setter 契约与原夹具一致
        final Class<?> entityClass = BenchmarkEntityFactory.fieldEntityClass(1000);
        entity = entityClass.getDeclaredConstructor().newInstance();
        
        // 初始化 MethodHandle
        methodHandleGetters = new ArrayList<>(TEST_COUNT);
        methodHandleSetters = new ArrayList<>(TEST_COUNT);
        
        // 初始化反射
        reflectionGetters = new ArrayList<>(TEST_COUNT);
        reflectionSetters = new ArrayList<>(TEST_COUNT);
        
        // 初始化 ReflectASM
        reflectasmMethodAccess = MethodAccess.get(entityClass);
        reflectasmGetterIndexes = new ArrayList<>(TEST_COUNT);
        reflectasmSetterIndexes = new ArrayList<>(TEST_COUNT);
        
        // 初始化 MethodInvokerFactory
        methodAccessors = MethodAccessors.of(entityClass);
        methodInvokerHelperGetterIndexes = new ArrayList<>(TEST_COUNT);
        methodInvokerHelperSetterIndexes = new ArrayList<>(TEST_COUNT);
        
        // 初始化 Hutool ReflectUtil
        hutoolGetters = new ArrayList<>(TEST_COUNT);
        hutoolSetters = new ArrayList<>(TEST_COUNT);
        
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        
        for (int i = 1; i <= TEST_COUNT; i++) {
            String fieldName = "field" + i;
            String capitalizedName = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            String getterName = "get" + capitalizedName;
            String setterName = "set" + capitalizedName;
            
            // 获取反射方法 - 参数类型为 Integer.class
            Method getter = entityClass.getMethod(getterName);
            Method setter = entityClass.getMethod(setterName, Integer.class);
            reflectionGetters.add(getter);
            reflectionSetters.add(setter);
            
            // 获取 MethodHandle
            // 接收者适配为 Object，invokeExact 调用点与动态实体类型解耦
            MethodHandle getterHandle = lookup.unreflect(getter)
                    .asType(MethodType.methodType(Object.class, Object.class));
            MethodHandle setterHandle = lookup.unreflect(setter)
                    .asType(MethodType.methodType(void.class, Object.class, Object.class));
            methodHandleGetters.add(getterHandle);
            methodHandleSetters.add(setterHandle);
            
            // 获取 ReflectASM 索引 - 参数类型为 Integer.class
            int reflectasmGetterIndex = reflectasmMethodAccess.getIndex(getterName);
            int reflectasmSetterIndex = reflectasmMethodAccess.getIndex(setterName, Integer.class);
            reflectasmGetterIndexes.add(reflectasmGetterIndex);
            reflectasmSetterIndexes.add(reflectasmSetterIndex);
            
            // 获取 MethodInvokerFactory 索引 - 参数类型为 Integer.class
            int methodInvokerHelperGetterIndex = methodAccessors.getMethodIndex(getterName);
            int methodInvokerHelperSetterIndex = methodAccessors.getMethodIndex(setterName, Integer.class);
            methodInvokerHelperGetterIndexes.add(methodInvokerHelperGetterIndex);
            methodInvokerHelperSetterIndexes.add(methodInvokerHelperSetterIndex);
            
            // 获取 Hutool ReflectUtil 方法
            hutoolGetters.add(getter);
            hutoolSetters.add(setter);
        }
    }
    
    // ==================== MethodHandle ====================
    
    @Benchmark
    public void test_MethodHandle_Getter(Blackhole bh) throws Throwable   {
        for (int i = 0; i < TEST_COUNT; i++) {
            MethodHandle getter = methodHandleGetters.get(i);
            Object result = getter.invokeExact((Object) entity);
            bh.consume(result);
        }
    }
    
    @Benchmark
    public Object test_MethodHandle_Setter(Blackhole bh) throws Throwable  {
        for (int i = 0; i < TEST_COUNT; i++) {
            MethodHandle setter = methodHandleSetters.get(i);
            setter.invokeExact(entity, testValue);
        }
        // 返回 entity 阻止 JIT 消除循环内操作（公平性：所有路径统一消费）
        return entity;
    }
    
    // ==================== MethodInvokerFactory (varargs) ====================
    
    @Benchmark
    public void test_MethodInvokerHelper_Getter_Varargs(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            int index = methodInvokerHelperGetterIndexes.get(i);
            Object result = methodAccessors.invoke(index, entity);
            bh.consume(result);
        }
    }
    
    @Benchmark
    public Object test_MethodInvokerHelper_Setter_Varargs(Blackhole bh) throws Exception  {
        for (int i = 0; i < TEST_COUNT; i++) {
            int index = methodInvokerHelperSetterIndexes.get(i);
            methodAccessors.invoke(index, entity, testValue);
        }
        // 返回 entity 阻止 JIT 消除循环内操作（公平性：所有路径统一消费）
        return entity;
    }
    
    // ==================== Hutool ReflectUtil ====================
    
    @Benchmark
    public void test_Hutool_Getter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            Method getter = hutoolGetters.get(i);
            Object result = ReflectUtil.invoke(entity, getter);
            bh.consume(result);
        }
    }
    
    @Benchmark
    public Object test_Hutool_Setter(Blackhole bh) throws Exception  {
        for (int i = 0; i < TEST_COUNT; i++) {
            Method setter = hutoolSetters.get(i);
            ReflectUtil.invoke(entity, setter, testValue);
        }
        // 返回 entity 阻止 JIT 消除循环内操作（公平性：所有路径统一消费）
        return entity;
    }
    
    @TearDown(Level.Trial)
    public void tearDown() {
        entity = null;

        // MethodHandle
        methodHandleGetters = null;
        methodHandleSetters = null;
        
        // Reflection
        reflectionGetters = null;
        reflectionSetters = null;
        
        // ReflectASM
        reflectasmMethodAccess = null;
        reflectasmGetterIndexes = null;
        reflectasmSetterIndexes = null;
        
        // MethodInvokerFactory
        methodAccessors = null;
        methodInvokerHelperGetterIndexes = null;
        methodInvokerHelperSetterIndexes = null;
        
        // Hutool ReflectUtil
        hutoolGetters = null;
        hutoolSetters = null;
    }
    
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker1000SingleMethodBenchmark.class.getName()});
    }
}
