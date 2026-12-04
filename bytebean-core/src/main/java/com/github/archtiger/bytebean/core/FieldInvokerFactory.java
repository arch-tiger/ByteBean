package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Objects;

/**
 * 字段访问器Factory，提供字段索引管理和缓存能力。
 * <p>
 * 该类实现了 {@link FieldInvoker}，在提供字段读写能力的同时，
 * 维护了字段名称到索引的映射，并支持按目标类进行缓存。
 * <p>
 * <b>特点：</b>
 * <ul>
 *   <li>使用 Caffeine 弱引用缓存，避免内存泄漏</li>
 *   <li>支持通过字段名获取索引</li>
 *   <li>当字段不存在或为final时，抛出IllegalArgumentException</li>
 *   <li>根据字段数量自动选择字节码或VarHandle实现</li>
 * </ul>
 *
 * @author archtiger
 */
public class FieldInvokerFactory implements FieldInvoker {

    /**
     * FieldInvokerFactory缓存，按目标Class索引。
     * 使用 Caffeine 弱引用缓存，在目标 Class 被卸载时自动清除缓存。
     */
    private static final Cache<Class<?>, FieldInvokerFactory> FIELD_INVOKER_FACTORY_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 实际的字段访问器数组
     * 可能是字节码生成或VarHandle实现。
     */
    private final FieldInvoker[] fieldInvokers;

    /**
     * 字段名称数组，按索引顺序排列。
     */
    private final String[] fieldNames;

    /**
     * 字段可写标记数组，按索引顺序排列，与 {@link #fieldNames} 一一对应。
     */
    private final boolean[] writable;

    private FieldInvokerFactory(FieldInvoker[] fieldInvokers,
                                String[] fieldNames,
                                boolean[] writable) {
        this.fieldInvokers = fieldInvokers;
        this.fieldNames = fieldNames;
        this.writable = writable;
    }

    /**
     * 创建 FieldInvokerFactory 实例
     *
     * @param targetClass 目标类
     * @return 访问器实例；目标类无可访问字段时为 null（字节码生成失败会自动回退到其他策略）
     */
    @Nullable
    public static FieldInvokerFactory of(Class<?> targetClass) {
        return FIELD_INVOKER_FACTORY_CACHE.get(targetClass, k -> {
            final List<FieldAccessMeta> fieldAccessMetaList = ByteBeanMemberResolver.resolveFields(targetClass);
            // 没有可访问字段时无法建立索引映射，也不存在可访问的成员，直接返回 null
            if (fieldAccessMetaList.isEmpty()) {
                return null;
            }

            // 三份并行数组，下标 i 对应同一个字段
            final String[] fieldNames = new String[fieldAccessMetaList.size()];
            final boolean[] writable = new boolean[fieldAccessMetaList.size()];
            final FieldInvoker[] fieldInvokers = new FieldInvoker[fieldAccessMetaList.size()];

            Class<?> currentClass = targetClass;
            FieldInvoker currentInvoker = invokerFor(targetClass);

            // fieldAccessList 是根据子类向上遍历的顺序
            for (int i = 0; i < fieldAccessMetaList.size(); i++) {
                final FieldAccessMeta fieldAccessMeta = fieldAccessMetaList.get(i);
                final Field field = fieldAccessMeta.field();

                final Class<?> declaringClass = field.getDeclaringClass();

                // 字段非当前类时必定是找到了父类，更新当前类并记录索引
                if (declaringClass != currentClass) {
                    currentClass = declaringClass;
                    currentInvoker = invokerFor(currentClass);
                }

                writable[i] = fieldAccessMeta.writable();
                fieldNames[i] = field.getName();
                fieldInvokers[i] = currentInvoker;
            }

            return new FieldInvokerFactory(fieldInvokers, fieldNames, writable);
        });

    }

    /**
     * 优先 ByteCode 策略，生成失败回退 VarHandle（VarHandle 必然成功）
     */
    private static FieldInvoker invokerFor(Class<?> declaringClass) {
        final FieldInvoker byteCode = FieldByteCodeInvoker.of(declaringClass);
        return Objects.requireNonNullElseGet(byteCode, () -> FieldVarHandleInvoker.of(declaringClass));
    }

    /**
     * 获取字段索引
     *
     * @param fieldName 字段名
     * @return 字段索引，若不存在则返回 -1
     */
    public int getFieldGetterIndex(String fieldName) {
        for (int i = 0; i < fieldNames.length; i++) {
            if (fieldNames[i].equals(fieldName)) {
                return i;
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 获取字段获取器索引，若不存在则抛出异常
     *
     * @param fieldName 字段名
     * @return 字段获取器索引
     * @throws IllegalArgumentException 当字段不存在时抛出
     */
    public int getFieldGetterIndexOrThrow(String fieldName) {
        int fieldGetterIndex = getFieldGetterIndex(fieldName);
        if (fieldGetterIndex == ExceptionCode.INVALID_INDEX) {
            throw new IllegalArgumentException("Cannot get field: " + fieldName);
        }

        return fieldGetterIndex;
    }

    /**
     * 获取字段设置器索引
     *
     * @param fieldName 字段名
     * @return 字段设置器索引，若不存在则返回 -1
     */
    public int getFieldSetterIndex(String fieldName) {
        for (int i = 0; i < fieldNames.length; i++) {
            // 不可写字段（如 final）不返回索引
            if (writable[i] && fieldNames[i].equals(fieldName)) {
                return i;
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 获取字段设置器索引，若不存在则抛出异常
     *
     * @param fieldName 字段名
     * @return 字段设置器索引
     * @throws IllegalArgumentException 当字段不存在或为final时抛出
     */
    public int getFieldSetterIndexOrThrow(String fieldName) {
        int fieldSetterIndex = getFieldSetterIndex(fieldName);
        if (fieldSetterIndex == ExceptionCode.INVALID_INDEX) {
            throw new IllegalArgumentException("Cannot set field: " + fieldName);
        }

        return fieldSetterIndex;
    }

    @Override
    public Object get(int index, Object instance) {
        return fieldInvokers[index].get(index, instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        fieldInvokers[index].set(index, instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        return fieldInvokers[index].getByte(index, instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        return fieldInvokers[index].getShort(index, instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        return fieldInvokers[index].getInt(index, instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        return fieldInvokers[index].getLong(index, instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        return fieldInvokers[index].getFloat(index, instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        return fieldInvokers[index].getDouble(index, instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        return fieldInvokers[index].getBoolean(index, instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        return fieldInvokers[index].getChar(index, instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        fieldInvokers[index].setByte(index, instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        fieldInvokers[index].setShort(index, instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        fieldInvokers[index].setInt(index, instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        fieldInvokers[index].setLong(index, instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        fieldInvokers[index].setFloat(index, instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        fieldInvokers[index].setDouble(index, instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        fieldInvokers[index].setBoolean(index, instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        fieldInvokers[index].setChar(index, instance, value);
    }
}
