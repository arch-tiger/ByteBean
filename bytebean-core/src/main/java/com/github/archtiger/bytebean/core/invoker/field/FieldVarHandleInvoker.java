package com.github.archtiger.bytebean.core.invoker.field;

import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;

/**
 * 基于 VarHandle 的字段访问器。
 * 当字段数量过多导致字节码生成不可行时，作为回退策略使用。
 * 使用 privateLookupIn 支持私有字段访问，性能接近直接字节码。
 */
public final class FieldVarHandleInvoker implements FieldInvoker {

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private final VarHandle[] varHandles;

    private final boolean[] writable;

    private final Class<?>[] fieldTypes;

    private FieldVarHandleInvoker(VarHandle[] varHandles, boolean[] writable, Class<?>[] fieldTypes) {
        this.varHandles = varHandles;
        this.writable = writable;
        this.fieldTypes = fieldTypes;
    }

    /**
     * @param targetClass 目标类
     * @return FieldVarHandleInvoker 实例
     */
    public static FieldVarHandleInvoker of(Class<?> targetClass) {
        final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(targetClass)
                .stream()
                .filter(e -> e.field().getDeclaringClass() == targetClass)
                .toList();

        final VarHandle[] varHandles = new VarHandle[fields.size()];
        final boolean[] writable = new boolean[fields.size()];
        final Class<?>[] fieldTypes = new Class<?>[fields.size()];

        try {
            final MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            for (int i = 0; i < varHandles.length; i++) {
                final FieldAccessMeta access = fields.get(i);
                varHandles[i] = privateLookup.findVarHandle(
                        targetClass, access.field().getName(), access.field().getType());
                writable[i] = access.writable();
                fieldTypes[i] = access.field().getType();
            }
        } catch (NoSuchFieldException | IllegalAccessException e) {
            throw new RuntimeException(e);
        }
        return new FieldVarHandleInvoker(varHandles, writable, fieldTypes);
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= varHandles.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
        }
    }

    private void checkWritable(int index) {
        checkIndex(index);
        if (!writable[index]) {
            throw new IllegalArgumentException(MessagePrefixes.CANNOT_WRITE_FIELD_PREFIX + index);
        }
    }

    private void checkType(int index, Class<?> expected) {
        if (fieldTypes[index] != expected) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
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
        checkType(index, byte.class);
        return (byte) varHandles[index].get(instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        checkIndex(index);
        checkType(index, short.class);
        return (short) varHandles[index].get(instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        checkIndex(index);
        checkType(index, int.class);
        return (int) varHandles[index].get(instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        checkIndex(index);
        checkType(index, long.class);
        return (long) varHandles[index].get(instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        checkIndex(index);
        checkType(index, float.class);
        return (float) varHandles[index].get(instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        checkIndex(index);
        checkType(index, double.class);
        return (double) varHandles[index].get(instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        checkIndex(index);
        checkType(index, boolean.class);
        return (boolean) varHandles[index].get(instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        checkIndex(index);
        checkType(index, char.class);
        return (char) varHandles[index].get(instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        checkWritable(index);
        checkType(index, byte.class);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        checkWritable(index);
        checkType(index, short.class);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        checkWritable(index);
        checkType(index, int.class);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        checkWritable(index);
        checkType(index, long.class);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        checkWritable(index);
        checkType(index, float.class);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        checkWritable(index);
        checkType(index, double.class);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        checkWritable(index);
        checkType(index, boolean.class);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        checkWritable(index);
        checkType(index, char.class);
        varHandles[index].set(instance, value);
    }
}
