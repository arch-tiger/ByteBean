package com.github.archtiger.bytebean.core.invoker.field;

import com.github.archtiger.bytebean.core.bytecode.field.FieldByteCodeInvokerGenerator;
import com.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;

/**
 * 基于字节码生成实现的字段访问器。
 * <p>
 * 通过 {@link FieldByteCodeInvokerGenerator} 获取目标类对应的访问器类并创建实例，
 * 所有字段读写直接委托给生成的实例。生成失败时 {@link #of(Class)} 返回 null。
 *
 * @author archtiger
 */
public final class FieldByteCodeInvoker implements FieldInvoker {

    private final FieldInvoker fieldInvoker;

    private FieldByteCodeInvoker(FieldInvoker fieldInvoker) {
        this.fieldInvoker = fieldInvoker;
    }

    /**
     * 创建目标类对应的字节码字段访问器。
     *
     * @param targetClass 目标类
     * @return 字段访问器；无法生成时为 null
     */
    @Nullable
    public static FieldByteCodeInvoker of(Class<?> targetClass) {
        final ByteCodeGenerateResult<Class<? extends FieldInvoker>> generateResult =
                FieldByteCodeInvokerGenerator.generateClass(targetClass);
        if (!generateResult.ok()) {
            return null;
        }
        try {

            final Class<? extends FieldInvoker> invokerClass = generateResult.invokerClass();
            final FieldInvoker fieldInvoker = Objects.requireNonNull(invokerClass).getDeclaredConstructor().newInstance();
            return new FieldByteCodeInvoker(fieldInvoker);

        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public Object get(int index, Object instance) {
        return fieldInvoker.get(index, instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        fieldInvoker.set(index, instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        return fieldInvoker.getByte(index, instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        return fieldInvoker.getShort(index, instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        return fieldInvoker.getInt(index, instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        return fieldInvoker.getLong(index, instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        return fieldInvoker.getFloat(index, instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        return fieldInvoker.getDouble(index, instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        return fieldInvoker.getBoolean(index, instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        return fieldInvoker.getChar(index, instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        fieldInvoker.setByte(index, instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        fieldInvoker.setShort(index, instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        fieldInvoker.setInt(index, instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        fieldInvoker.setLong(index, instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        fieldInvoker.setFloat(index, instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        fieldInvoker.setDouble(index, instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        fieldInvoker.setBoolean(index, instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        fieldInvoker.setChar(index, instance, value);
    }
}
