package com.github.archtiger.bytebean.core.invoker.field;

import com.github.archtiger.bytebean.core.support.model.FieldAccess;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;

/**
 * 基于VarHandle的字段访问器，为大量字段场景提供高性能字段读写能力。
 * <p>
 * 当类的字段数量超过阈值（默认500）时，使用VarHandle实现而非字节码生成。
 * VarHandle是Java 9引入的轻量级对象引用和数组访问API，性能接近直接字节码访问。
 * <p>
 * <b>特点：</b>
 * <ul>
 *   <li>使用privateLookupIn支持私有字段访问</li>
 *   <li>相比反射调用，性能提升约3-5倍</li>
 *   <li>内存占用小，无字节码生成开销</li>
 * </ul>
 *
 * @author ZIJIDELU
 */
public final class FieldVarHandleInvoker implements FieldInvoker {

    /**
     * MethodHandles.Lookup实例，用于创建VarHandle。
     */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * VarHandle数组，按字段索引排列。
     * 每个VarHandle对应一个字段，支持直接读写。
     */
    private final VarHandle[] varHandles;

    /**
     * 字段可写标记，按索引顺序排列，与 {@link #varHandles} 一一对应。
     */
    private final boolean[] writable;

    private FieldVarHandleInvoker(VarHandle[] varHandles, boolean[] writable) {
        this.varHandles = varHandles;
        this.writable = writable;
    }

    /**
     * 创建基于VarHandle的字段访问器
     *
     * @param targetClass 目标类
     * @return FieldVarHandleInvoker 实例
     */
    public static FieldVarHandleInvoker of(Class<?> targetClass) {
        List<FieldAccess> fields = ByteBeanMemberResolver.resolveFields(targetClass);
        VarHandle[] varHandles = new VarHandle[fields.size()];
        boolean[] writable = new boolean[fields.size()];
        try {
            MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            for (int i = 0; i < varHandles.length; i++) {
                FieldAccess access = fields.get(i);
                varHandles[i] = privateLookup.findVarHandle(
                        targetClass, access.field().getName(), access.field().getType());
                writable[i] = access.writable();
            }
        } catch (NoSuchFieldException | IllegalAccessException e) {
            throw new RuntimeException(e);
        }
        return new FieldVarHandleInvoker(varHandles, writable);
    }

    /**
     * 检查索引是否在有效范围内。
     * 索引是 ByteBean 定义的成员索引，非法索引属于参数错误，统一抛出 IllegalArgumentException，
     * 与字节码路径 {@code AsmUtil.throwIAEForField} 保持一致。
     */
    private void checkIndex(int index) {
        if (index < 0 || index >= varHandles.length) {
            throw new IllegalArgumentException("Invalid field index: " + index);
        }
    }

    /**
     * 检查索引对应字段是否可写。
     * 不可写字段（如 final）抛出 IllegalArgumentException，与字节码路径对齐。
     */
    private void checkWritable(int index) {
        checkIndex(index);
        if (!writable[index]) {
            throw new IllegalArgumentException("Cannot write field at index: " + index);
        }
    }

    @Override
    public Object get(int index, Object instance) {
        checkIndex(index);
        return varHandles[index].get(instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        checkWritable(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        checkIndex(index);
        return (byte) varHandles[index].get(instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        checkIndex(index);
        return (short) varHandles[index].get(instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        checkIndex(index);
        return (int) varHandles[index].get(instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        checkIndex(index);
        return (long) varHandles[index].get(instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        checkIndex(index);
        return (float) varHandles[index].get(instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        checkIndex(index);
        return (double) varHandles[index].get(instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        checkIndex(index);
        return (boolean) varHandles[index].get(instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        checkIndex(index);
        return (char) varHandles[index].get(instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        checkWritable(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        checkWritable(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        checkWritable(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        checkWritable(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        checkWritable(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        checkWritable(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        checkWritable(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        checkWritable(index);
        varHandles[index].set(instance, value);
    }
}
