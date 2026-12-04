package com.github.archtiger.bytebean.core.jmh.invoker.field;

import cn.hutool.core.util.ReflectUtil;
import com.esotericsoftware.reflectasm.FieldAccess;
import com.github.archtiger.bytebean.core.fixtures.entity.Field10Entity;
import com.github.archtiger.bytebean.core.FieldAccessors;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

/**
 * 字段访问性能基准测试 - 10字段实体
 * <p>
 * 对比六种字段访问方式的性能（JMH 用例 PF-001，详见 docs/性能基准/FieldInvokerJMH性能基准用例.md）：
 * 1. 直接调用 getter / setter（主基线）
 * 2. 标准 Java 反射
 * 3. Hutool ReflectUtil 反射工具
 * 4. VarHandle（FieldVarHandleInvoker，Java 9+）
 * 5. MethodHandle（Java 9+ 方法句柄）
 * 6. ByteBean FieldAccessors（聚合访问器）
 * 另保留 ReflectASM 作为历史对照。
 *
 * @author ZIJIDELU
 * @datetime 2026/1/21
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 2)
@Measurement(iterations = 5, time = 2)
@Fork(1)
@State(Scope.Benchmark)
public class FieldInvoker10Benchmark {

    /**
     * 测试实体
     */
    private Field10Entity entity;

    /**
     * 标准反射方式：使用 Field 对象
     */
    private Field standardReflectionField;

    /**
     * ReflectASM 方式：使用 FieldAccess
     */
    private FieldAccess reflectasmAccess;
    private int reflectasmFieldIndex;
    private int reflectasmFirstFieldIndex;
    private int reflectasmMiddleFieldIndex;
    private int reflectasmLastFieldIndex;

    /**
     * VarHandle 方式：使用 FieldVarHandleInvoker
     */
    private FieldVarHandleInvoker varHandleInvoker;
    private int varHandleFieldIndex;
    private int varHandleFirstFieldIndex;
    private int varHandleMiddleFieldIndex;
    private int varHandleLastFieldIndex;

    /**
     * ByteBean 聚合访问器方式。
     */
    private FieldAccessors fieldAccessors;
    private int fieldInvokerFieldIndex;
    private int fieldInvokerFirstFieldIndex;
    private int fieldInvokerMiddleFieldIndex;
    private int fieldInvokerLastFieldIndex;

    /**
     * MethodHandle 方式：绑定 field5 的 getter / setter。
     */
    private MethodHandle field5GetterHandle;
    private MethodHandle field5SetterHandle;

    @Setup(Level.Trial)
    public void setup() throws Exception {
        entity = new Field10Entity();

        // 初始化 MethodHandle：复用 field5 的 getter / setter，避免基准内查找方法
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        field5GetterHandle = lookup.findVirtual(
                Field10Entity.class, "getField5", MethodType.methodType(Integer.class));
        field5SetterHandle = lookup.findVirtual(
                Field10Entity.class, "setField5", MethodType.methodType(void.class, Integer.class));

        // 初始化标准反射 - 使用中间字段 field5
        standardReflectionField = Field10Entity.class.getDeclaredField("field5");
        standardReflectionField.setAccessible(true);

        // 初始化 ReflectASM
        reflectasmAccess = FieldAccess.get(Field10Entity.class);
        reflectasmFieldIndex = reflectasmAccess.getIndex("field5");
        reflectasmFirstFieldIndex = reflectasmAccess.getIndex("field1");
        reflectasmMiddleFieldIndex = reflectasmAccess.getIndex("field5");
        reflectasmLastFieldIndex = reflectasmAccess.getIndex("field10");

        // 初始化 VarHandle
        varHandleInvoker = FieldVarHandleInvoker.of(Field10Entity.class);
        fieldAccessors = FieldAccessors.of(Field10Entity.class);
        fieldInvokerFieldIndex = fieldAccessors.getFieldGetterIndex("field5");
        fieldInvokerFirstFieldIndex = fieldAccessors.getFieldGetterIndex("field1");
        fieldInvokerMiddleFieldIndex = fieldAccessors.getFieldGetterIndex("field5");
        fieldInvokerLastFieldIndex = fieldAccessors.getFieldGetterIndex("field10");
        varHandleFieldIndex = fieldInvokerFieldIndex;
        varHandleFirstFieldIndex = fieldInvokerFirstFieldIndex;
        varHandleMiddleFieldIndex = fieldInvokerMiddleFieldIndex;
        varHandleLastFieldIndex = fieldInvokerLastFieldIndex;
    }

    @Benchmark
    public Object directGet() {
        return entity.getField5();
    }

    @Benchmark
    public void directSet(Blackhole blackhole) {
        entity.setField5(999);
        blackhole.consume(entity.field5);
    }

    @Benchmark
    public Object methodHandleGet() throws Throwable {
        // invokeExact 保持精确类型，无额外类型适配开销（公平性：避免 invoke 路径的类型校验差异）
        return field5GetterHandle.invokeExact(entity);
    }

    @Benchmark
    public void methodHandleSet(Blackhole blackhole) throws Throwable {
        field5SetterHandle.invokeExact(entity, 999);
        blackhole.consume(entity.field5);
    }

    @Benchmark
    public Object fieldVarHandleInvokerGet() {
        return varHandleInvoker.get(varHandleFieldIndex, entity);
    }

    @Benchmark
    public void fieldVarHandleInvokerSet(Blackhole bh) {
        varHandleInvoker.set(varHandleFieldIndex, entity, 999);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public Object standardReflectionGet() throws IllegalAccessException {
        return standardReflectionField.get(entity);
    }

    @Benchmark
    public void standardReflectionSet(Blackhole bh) throws IllegalAccessException   {
        standardReflectionField.set(entity, 999);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public Object reflectasmGet() {
        return reflectasmAccess.get(entity, reflectasmFieldIndex);
    }

    @Benchmark
    public void reflectasmSet(Blackhole bh) {
        reflectasmAccess.set(entity, reflectasmFieldIndex, 999);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public Object fieldInvokerGet() {
        return fieldAccessors.get(fieldInvokerFieldIndex, entity);
    }

    @Benchmark
    public void fieldInvokerSet(Blackhole bh) {
        fieldAccessors.set(fieldInvokerFieldIndex, entity, 999);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public void reflectUtilGetMultipleFields(Blackhole bh) throws IllegalAccessException   {
        ReflectUtil.getFieldValue(entity, "field5");
        ReflectUtil.setFieldValue(entity, "field5", 1);
        ReflectUtil.getFieldValue(entity, "field5");
        ReflectUtil.setFieldValue(entity, "field5", 2);
        ReflectUtil.getFieldValue(entity, "field5");
        ReflectUtil.setFieldValue(entity, "field5", 3);
        ReflectUtil.getFieldValue(entity, "field5");
        ReflectUtil.setFieldValue(entity, "field5", 4);
        ReflectUtil.getFieldValue(entity, "field5");
        ReflectUtil.setFieldValue(entity, "field5", 5);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public void fieldVarHandleInvokerGetMultipleFields(Blackhole bh) {
        varHandleInvoker.get(varHandleFieldIndex, entity);
        varHandleInvoker.set(varHandleFieldIndex, entity, 1);
        varHandleInvoker.get(varHandleFieldIndex, entity);
        varHandleInvoker.set(varHandleFieldIndex, entity, 2);
        varHandleInvoker.get(varHandleFieldIndex, entity);
        varHandleInvoker.set(varHandleFieldIndex, entity, 3);
        varHandleInvoker.get(varHandleFieldIndex, entity);
        varHandleInvoker.set(varHandleFieldIndex, entity, 4);
        varHandleInvoker.get(varHandleFieldIndex, entity);
        varHandleInvoker.set(varHandleFieldIndex, entity, 5);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public void fieldInvokerGetMultipleFields(Blackhole bh) {
        fieldAccessors.get(fieldInvokerFieldIndex, entity);
        fieldAccessors.set(fieldInvokerFieldIndex, entity, 1);
        fieldAccessors.get(fieldInvokerFieldIndex, entity);
        fieldAccessors.set(fieldInvokerFieldIndex, entity, 2);
        fieldAccessors.get(fieldInvokerFieldIndex, entity);
        fieldAccessors.set(fieldInvokerFieldIndex, entity, 3);
        fieldAccessors.get(fieldInvokerFieldIndex, entity);
        fieldAccessors.set(fieldInvokerFieldIndex, entity, 4);
        fieldAccessors.get(fieldInvokerFieldIndex, entity);
        fieldAccessors.set(fieldInvokerFieldIndex, entity, 5);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public void standardReflectionGetMultipleFields(Blackhole bh) throws IllegalAccessException   {
        standardReflectionField.get(entity);
        standardReflectionField.set(entity, 1);
        standardReflectionField.get(entity);
        standardReflectionField.set(entity, 2);
        standardReflectionField.get(entity);
        standardReflectionField.set(entity, 3);
        standardReflectionField.get(entity);
        standardReflectionField.set(entity, 4);
        standardReflectionField.get(entity);
        standardReflectionField.set(entity, 5);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public void reflectasmGetMultipleFields(Blackhole bh) {
        reflectasmAccess.get(entity, reflectasmFieldIndex);
        reflectasmAccess.set(entity, reflectasmFieldIndex, 1);
        reflectasmAccess.get(entity, reflectasmFieldIndex);
        reflectasmAccess.set(entity, reflectasmFieldIndex, 2);
        reflectasmAccess.get(entity, reflectasmFieldIndex);
        reflectasmAccess.set(entity, reflectasmFieldIndex, 3);
        reflectasmAccess.get(entity, reflectasmFieldIndex);
        reflectasmAccess.set(entity, reflectasmFieldIndex, 4);
        reflectasmAccess.get(entity, reflectasmFieldIndex);
        reflectasmAccess.set(entity, reflectasmFieldIndex, 5);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public Object fieldVarHandleInvokerGetFirstField() {
        return varHandleInvoker.get(varHandleFirstFieldIndex, entity);
    }

    @Benchmark
    public Object fieldVarHandleInvokerGetMiddleField() {
        return varHandleInvoker.get(varHandleMiddleFieldIndex, entity);
    }

    @Benchmark
    public Object fieldVarHandleInvokerGetLastField() {
        return varHandleInvoker.get(varHandleLastFieldIndex, entity);
    }

    @Benchmark
    public Object fieldInvokerGetFirstField() {
        return fieldAccessors.get(fieldInvokerFirstFieldIndex, entity);
    }

    @Benchmark
    public Object fieldInvokerGetMiddleField() {
        return fieldAccessors.get(fieldInvokerMiddleFieldIndex, entity);
    }

    @Benchmark
    public Object fieldInvokerGetLastField() {
        return fieldAccessors.get(fieldInvokerLastFieldIndex, entity);
    }

    @Benchmark
    public Object reflectasmGetFirstField() {
        return reflectasmAccess.get(entity, reflectasmFirstFieldIndex);
    }

    @Benchmark
    public Object reflectasmGetMiddleField() {
        return reflectasmAccess.get(entity, reflectasmMiddleFieldIndex);
    }

    @Benchmark
    public Object reflectasmGetLastField() {
        return reflectasmAccess.get(entity, reflectasmLastFieldIndex);
    }

    @Benchmark
    public Object reflectUtilGet() {
        return ReflectUtil.getFieldValue(entity, "field5");
    }

    @Benchmark
    public void reflectUtilSet(Blackhole bh) {
        ReflectUtil.setFieldValue(entity, "field5", 999);
        // 消费状态字段防 JIT DCE
        bh.consume(entity);
    }

    @Benchmark
    public Object fieldVarHandleInvokerMixedOperations() {
        varHandleInvoker.set(varHandleFieldIndex, entity, 100);
        Object result = varHandleInvoker.get(varHandleFieldIndex, entity);
        varHandleInvoker.set(varHandleFieldIndex, entity, 200);
        return varHandleInvoker.get(varHandleFieldIndex, entity);
    }

    @Benchmark
    public Object fieldInvokerMixedOperations() {
        fieldAccessors.set(fieldInvokerFieldIndex, entity, 100);
        Object result = fieldAccessors.get(fieldInvokerFieldIndex, entity);
        fieldAccessors.set(fieldInvokerFieldIndex, entity, 200);
        return fieldAccessors.get(fieldInvokerFieldIndex, entity);
    }

    @Benchmark
    public Object reflectasmMixedOperations() {
        reflectasmAccess.set(entity, reflectasmFieldIndex, 100);
        Object result = reflectasmAccess.get(entity, reflectasmFieldIndex);
        reflectasmAccess.set(entity, reflectasmFieldIndex, 200);
        return reflectasmAccess.get(entity, reflectasmFieldIndex);
    }

    @Benchmark
    public Object standardReflectionMixedOperations() throws IllegalAccessException  {
        standardReflectionField.set(entity, 100);
        Object result = standardReflectionField.get(entity);
        standardReflectionField.set(entity, 200);
        return standardReflectionField.get(entity);
    }

    @Benchmark
    public Object reflectUtilMixedOperations() {
        ReflectUtil.setFieldValue(entity, "field5", 100);
        Object result = ReflectUtil.getFieldValue(entity, "field5");
        ReflectUtil.setFieldValue(entity, "field5", 200);
        return ReflectUtil.getFieldValue(entity, "field5");
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvoker10Benchmark.class.getName()});
    }
}
