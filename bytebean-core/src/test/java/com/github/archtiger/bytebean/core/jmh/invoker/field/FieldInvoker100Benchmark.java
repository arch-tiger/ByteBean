package com.github.archtiger.bytebean.core.jmh.invoker.field;

import cn.hutool.core.util.ReflectUtil;
import com.esotericsoftware.reflectasm.FieldAccess;
import com.github.archtiger.bytebean.core.fixtures.entity.Field100Entity;
import com.github.archtiger.bytebean.core.FieldAccessors;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

/**
 * 字段访问性能基准测试 - 100字段实体
 * <p>
 * 对比五种字段访问方式的性能：
 * 1. Hutool ReflectUtil 反射工具
 * 2. FieldVarHandleInvoker (Java 9+)
 * 3. 标准 Java 反射
 * 4. ReflectASM (字节码生成)
 * 5. FieldInvokerFactory (封装了 FieldVarHandleInvoker)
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
public class FieldInvoker100Benchmark {

    private Field100Entity entity;
    private Field standardReflectionField;
    private FieldAccess reflectasmAccess;
    private int reflectasmFieldIndex;
    private int reflectasmFirstFieldIndex;
    private int reflectasmMiddleFieldIndex;
    private int reflectasmLastFieldIndex;

    private FieldVarHandleInvoker varHandleInvoker;
    private int varHandleFieldIndex;
    private int varHandleFirstFieldIndex;
    private int varHandleMiddleFieldIndex;
    private int varHandleLastFieldIndex;

    private FieldAccessors fieldAccessors;
    private int fieldInvokerFieldIndex;
    private int fieldInvokerFirstFieldIndex;
    private int fieldInvokerMiddleFieldIndex;
    private int fieldInvokerLastFieldIndex;

    @Setup(Level.Trial)
    public void setup() throws Exception {
        entity = new Field100Entity();

        standardReflectionField = Field100Entity.class.getDeclaredField("field50");
        standardReflectionField.setAccessible(true);

        reflectasmAccess = FieldAccess.get(Field100Entity.class);
        reflectasmFieldIndex = reflectasmAccess.getIndex("field50");
        reflectasmFirstFieldIndex = reflectasmAccess.getIndex("field1");
        reflectasmMiddleFieldIndex = reflectasmAccess.getIndex("field50");
        reflectasmLastFieldIndex = reflectasmAccess.getIndex("field100");

        varHandleInvoker = FieldVarHandleInvoker.of(Field100Entity.class);
        fieldAccessors = FieldAccessors.of(Field100Entity.class);
        fieldInvokerFieldIndex = fieldAccessors.getFieldGetterIndex("field50");
        fieldInvokerFirstFieldIndex = fieldAccessors.getFieldGetterIndex("field1");
        fieldInvokerMiddleFieldIndex = fieldAccessors.getFieldGetterIndex("field50");
        fieldInvokerLastFieldIndex = fieldAccessors.getFieldGetterIndex("field100");
        varHandleFieldIndex = fieldInvokerFieldIndex;
        varHandleFirstFieldIndex = fieldInvokerFirstFieldIndex;
        varHandleMiddleFieldIndex = fieldInvokerMiddleFieldIndex;
        varHandleLastFieldIndex = fieldInvokerLastFieldIndex;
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
        ReflectUtil.getFieldValue(entity, "field50");
        ReflectUtil.setFieldValue(entity, "field50", 1);
        ReflectUtil.getFieldValue(entity, "field50");
        ReflectUtil.setFieldValue(entity, "field50", 2);
        ReflectUtil.getFieldValue(entity, "field50");
        ReflectUtil.setFieldValue(entity, "field50", 3);
        ReflectUtil.getFieldValue(entity, "field50");
        ReflectUtil.setFieldValue(entity, "field50", 4);
        ReflectUtil.getFieldValue(entity, "field50");
        ReflectUtil.setFieldValue(entity, "field50", 5);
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
        return ReflectUtil.getFieldValue(entity, "field50");
    }

    @Benchmark
    public void reflectUtilSet(Blackhole bh) {
        ReflectUtil.setFieldValue(entity, "field50", 999);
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
        ReflectUtil.setFieldValue(entity, "field50", 100);
        Object result = ReflectUtil.getFieldValue(entity, "field50");
        ReflectUtil.setFieldValue(entity, "field50", 200);
        return ReflectUtil.getFieldValue(entity, "field50");
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{FieldInvoker100Benchmark.class.getName()});
    }
}
