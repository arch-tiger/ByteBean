package com.github.archtiger.bytebean.core.jmh.invoker.method;

import cn.hutool.core.util.ReflectUtil;
import com.esotericsoftware.reflectasm.MethodAccess;
import com.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.core.fixtures.entity.Field10Entity;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.reflect.Method;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * MethodInvoker 性能测试 - 10 字段版本（JMH 用例 PF-002）。
 * <p>
 * 只测试 getter / setter 调用：对比直接调用、传统反射、Hutool、MethodHandle、ByteBean Accessor
 * 五种方式，并以 VarHandle 字段直读作为参考基线；所有字段均为对象类型（Integer）。
 * 用例编号、规模与判定标准见 {@code docs/性能基准/MethodInvokerJMH性能基准用例.md}。
 *
 * @author ZIJIDELU
 * @datetime 2026/1/15
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 2, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvoker10Benchmark {

    private static final int TEST_COUNT = 10;
    
    private Field10Entity entity;
    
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

    // ========== MethodHandleInvoker ==========
    private MethodHandleInvoker methodHandleInvoker;
    private List<Integer> methodHandleInvokerGetterIndexes;
    private List<Integer> methodHandleInvokerSetterIndexes;

    // ========== Hutool ReflectUtil ==========
    private List<Method> hutoolGetters;
    private List<Method> hutoolSetters;

    // ========== VarHandle（字段直读参考基线） ==========
    private List<VarHandle> fieldVarHandles;
    
    private Integer testValue = 100;
    
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new Field10Entity();
        
        // 初始化 MethodHandle
        methodHandleGetters = new ArrayList<>(TEST_COUNT);
        methodHandleSetters = new ArrayList<>(TEST_COUNT);
        
        // 初始化反射
        reflectionGetters = new ArrayList<>(TEST_COUNT);
        reflectionSetters = new ArrayList<>(TEST_COUNT);
        
        // 初始化 ReflectASM
        reflectasmMethodAccess = MethodAccess.get(Field10Entity.class);
        reflectasmGetterIndexes = new ArrayList<>(TEST_COUNT);
        reflectasmSetterIndexes = new ArrayList<>(TEST_COUNT);
        
        // 初始化 MethodInvokerFactory
        methodAccessors = MethodAccessors.of(Field10Entity.class);
        methodInvokerHelperGetterIndexes = new ArrayList<>(TEST_COUNT);
        methodInvokerHelperSetterIndexes = new ArrayList<>(TEST_COUNT);

        // 初始化 MethodHandleInvoker
        methodHandleInvoker = MethodHandleInvoker.of(Field10Entity.class);
        methodHandleInvokerGetterIndexes = new ArrayList<>(TEST_COUNT);
        methodHandleInvokerSetterIndexes = new ArrayList<>(TEST_COUNT);

        // 初始化 Hutool ReflectUtil
        hutoolGetters = new ArrayList<>(TEST_COUNT);
        hutoolSetters = new ArrayList<>(TEST_COUNT);
        
        MethodHandles.Lookup lookup = MethodHandles.lookup();

        // 初始化 VarHandle：用 privateLookupIn 取得实体 nest 权限，按字段名定位字段句柄
        fieldVarHandles = new ArrayList<>(TEST_COUNT);
        MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(Field10Entity.class, lookup);

        for (int i = 1; i <= TEST_COUNT; i++) {
            String fieldName = "field" + i;
            String capitalizedName = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            String getterName = "get" + capitalizedName;
            String setterName = "set" + capitalizedName;
            
            // 获取字段 VarHandle：字段直读基线，与方法调用形成开销对照
            fieldVarHandles.add(entityLookup.findVarHandle(
                    Field10Entity.class, fieldName, Integer.class));

            // 获取反射方法 - 参数类型为 Integer.class
            Method getter = Field10Entity.class.getMethod(getterName);
            Method setter = Field10Entity.class.getMethod(setterName, Integer.class);
            reflectionGetters.add(getter);
            reflectionSetters.add(setter);
            
            // 获取 MethodHandle
            MethodHandle getterHandle = lookup.unreflect(getter);
            MethodHandle setterHandle = lookup.unreflect(setter);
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

            // 获取 MethodHandleInvoker 索引 - 参数类型为 Integer.class（从 MethodInvokerFactory 获取）
            int methodHandleInvokerGetterIndex = methodAccessors.getMethodIndex(getterName);
            int methodHandleInvokerSetterIndex = methodAccessors.getMethodIndex(setterName, Integer.class);
            methodHandleInvokerGetterIndexes.add(methodHandleInvokerGetterIndex);
            methodHandleInvokerSetterIndexes.add(methodHandleInvokerSetterIndex);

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
            Object result = getter.invokeExact(entity);
            bh.consume(result);  // 消费返回值防 DCE
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    @Benchmark
    public void test_MethodHandle_Setter(Blackhole bh) throws Throwable   {
        for (int i = 0; i < TEST_COUNT; i++) {
            MethodHandle setter = methodHandleSetters.get(i);
            setter.invokeExact(entity, testValue);
            bh.consume(entity);  // 消费 entity 防 DCE
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    // ==================== Reflection ====================

    @Benchmark
    public void test_Reflection_Getter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            Method getter = reflectionGetters.get(i);
            Object result = getter.invoke(entity);
            bh.consume(result);  // 消费返回值防 DCE
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    @Benchmark
    public void test_Reflection_Setter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            Method setter = reflectionSetters.get(i);
            setter.invoke(entity, testValue);
            bh.consume(entity);  // 消费 entity 防 DCE
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    // ==================== ReflectASM ====================

    @Benchmark
    public void test_ReflectASM_Getter(Blackhole bh) {
        for (int i = 0; i < TEST_COUNT; i++) {
            int index = reflectasmGetterIndexes.get(i);
            Object result = reflectasmMethodAccess.invoke(entity, index);
            bh.consume(result);  // 消费返回值防 DCE
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    @Benchmark
    public void test_ReflectASM_Setter(Blackhole bh) {
        for (int i = 0; i < TEST_COUNT; i++) {
            int index = reflectasmSetterIndexes.get(i);
            reflectasmMethodAccess.invoke(entity, index, testValue);
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    // ==================== MethodInvokerFactory (varargs) ====================

    @Benchmark
    public void test_MethodInvokerHelper_Getter_Varargs(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            int index = methodInvokerHelperGetterIndexes.get(i);
            Object result = methodAccessors.invoke(index, entity);
            bh.consume(result);
        }
        // 循环整体消费
        bh.consume(entity);
    }

    @Benchmark
    public void test_MethodInvokerHelper_Setter_Varargs(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            int index = methodInvokerHelperSetterIndexes.get(i);
            methodAccessors.invoke1(index, entity, testValue);
        }
        // 循环整体消费
        bh.consume(entity);
    }

    // ==================== MethodHandleInvoker ====================

    @Benchmark
    public void test_MethodHandleInvoker_Getter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            int index = methodHandleInvokerGetterIndexes.get(i);
            Object result = methodHandleInvoker.invoke(index, entity);
            bh.consume(result);  // 消费返回值防 DCE
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    @Benchmark
    public void test_MethodHandleInvoker_Setter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            int index = methodHandleInvokerSetterIndexes.get(i);
            methodHandleInvoker.invoke1(index, entity, testValue);
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    // ==================== Hutool ReflectUtil ====================

    @Benchmark
    public void test_Hutool_Getter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            Method getter = hutoolGetters.get(i);
            Object result = ReflectUtil.invoke(entity, getter);
            bh.consume(result);  // 消费返回值防 DCE
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    @Benchmark
    public void test_Hutool_Setter(Blackhole bh) throws Exception   {
        for (int i = 0; i < TEST_COUNT; i++) {
            Method setter = hutoolSetters.get(i);
            ReflectUtil.invoke(entity, setter, testValue);
        }
        // 循环整体消费：防止循环体被 JIT 消除
        bh.consume(entity);
    }

    // ==================== Direct（编译期静态绑定的主基线） ====================

    @Benchmark
    public void test_Direct_Getter(Blackhole blackhole) {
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
    }

    @Benchmark
    public void test_Direct_Setter(Blackhole blackhole) {
        entity.setField1(testValue);
        entity.setField2(testValue);
        entity.setField3(testValue);
        entity.setField4(testValue);
        entity.setField5(testValue);
        entity.setField6(testValue);
        entity.setField7(testValue);
        entity.setField8(testValue);
        entity.setField9(testValue);
        entity.setField10(testValue);
        blackhole.consume(entity);
    }

    // ==================== VarHandle（字段直读参考基线） ====================

    @Benchmark
    public void test_VarHandle_Getter(Blackhole blackhole) {
        for (int i = 0; i < TEST_COUNT; i++) {
            blackhole.consume(fieldVarHandles.get(i).get(entity));
        }
    }

    @Benchmark
    public void test_VarHandle_Setter(Blackhole blackhole) {
        for (int i = 0; i < TEST_COUNT; i++) {
            fieldVarHandles.get(i).set(entity, testValue);
        }
        blackhole.consume(entity);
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

        // MethodHandleInvoker
        methodHandleInvoker = null;
        methodHandleInvokerGetterIndexes = null;
        methodHandleInvokerSetterIndexes = null;

        // Hutool ReflectUtil
        hutoolGetters = null;
        hutoolSetters = null;

        // VarHandle 字段直读基线
        fieldVarHandles = null;
    }
    
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvoker10Benchmark.class.getName()});
    }
}
