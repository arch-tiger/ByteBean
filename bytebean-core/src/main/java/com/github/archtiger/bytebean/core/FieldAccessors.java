package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.core.support.utils.AsmUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Objects;

/**
 * 字段访问器集合，聚合目标类及其父类的所有可访问字段，
 * 维护统一索引空间并委托给对应声明类的 {@link FieldInvoker} 执行读写。
 * <p>
 * 该类同时实现了 {@link FieldInvoker} 接口，对调用方呈现为单个高性能字段访问器；
 * 内部将字段索引映射到具体声明类的基础 invoker（优先字节码、失败回退 VarHandle），
 * 并支持按目标 Class 进行全局缓存。
 * <p>
 * 调用方传入的是继承链统一索引，基础 invoker 只接受声明类内局部索引；
 * 本类在转发前完成「统一索引 → 声明类 + 局部索引」的转换，避免父类字段被误读 / 误写。
 * <p>
 * <b>核心职责：</b>
 * <ul>
 *   <li>解析目标类继承链上的全部可访问字段，分配唯一索引</li>
 *   <li>根据字段声明类路由到对应的基础 {@link FieldInvoker} 执行读写，并转换索引层</li>
 *   <li>提供字段名 → 索引的查询能力（含 get / set 独立入口）</li>
 *   <li>使用 Caffeine 弱引用缓存，目标 Class 被卸载时自动清除</li>
 * </ul>
 *
 * @author archtiger
 */
public final class FieldAccessors implements FieldInvoker {

    /**
     * FieldAccessors 全局缓存，按目标 Class 索引。
     * 使用 Caffeine 弱引用，在目标 Class 被卸载时自动清除缓存条目。
     */
    private static final Cache<Class<?>, FieldAccessors> FIELD_ACCESSORS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 与 fieldNames / writable 并行的字段访问器数组。
     * 下标 i 处的 FieldInvoker 负责 fieldNames[i] 字段的实际读写，
     * 该 invoker 是按字段声明类（declaringClass）创建的基础 invoker，
     * 同一声明类的字段共享同一个 invoker 实例。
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

    /**
     * 每个统一索引对应的「声明类内局部索引」数组。
     * <p>
     * 基础 invoker 只认识当前类声明字段的 0..N-1 下标；统一索引包含子类字段偏移，
     * 不能直接透传。该数组与 {@link #fieldInvokers} 配套使用：转发时以
     * {@code localIndexes[index]} 作为基础 invoker 的索引入参。
     */
    private final int[] localIndexes;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     * 四份并行数组的下标必须严格对齐：fieldInvokers[i] / fieldNames[i] / writable[i] / localIndexes[i] 指向同一个字段。
     *
     * @param fieldInvokers 按字段声明类路由的基础访问器数组
     * @param fieldNames    字段名称数组，按统一索引空间排列
     * @param writable      字段可写标记数组，与 fieldNames 一一对应
     * @param localIndexes  统一索引对应的声明类内局部索引数组，与 fieldNames 一一对应
     */
    private FieldAccessors(FieldInvoker[] fieldInvokers,
                           String[] fieldNames,
                           boolean[] writable,
                           int[] localIndexes) {
        this.fieldInvokers = fieldInvokers;
        this.fieldNames = fieldNames;
        this.writable = writable;
        this.localIndexes = localIndexes;
    }

    /**
     * 为目标类创建 FieldAccessors 实例（有缓存）。
     * <p>
     * 解析目标类及其父类的全部可访问字段，分配统一索引空间；
     * 按字段的声明类（declaringClass）路由到对应的基础 FieldInvoker，
     * 同一声明类的字段共享同一个 invoker；同时记录每个统一索引在该声明类内的局部索引。
     *
     * @param targetClass 目标类，不能为 null
     * @return FieldAccessors 实例；目标类无可访问字段时返回 null（缓存中该 key 映射为 null）
     */
    @Nullable
    public static FieldAccessors of(Class<?> targetClass) {
        return FIELD_ACCESSORS_CACHE.get(targetClass, k -> {
            final List<FieldAccessMeta> fieldAccessMetaList = ByteBeanMemberResolver.resolveFields(targetClass);
            // 没有可访问字段时无法建立索引映射，也不存在可访问的成员，直接返回 null
            if (fieldAccessMetaList.isEmpty()) {
                return null;
            }

            // 四份并行数组，下标 i 对应同一个字段
            final String[] fieldNames = new String[fieldAccessMetaList.size()];
            final boolean[] writable = new boolean[fieldAccessMetaList.size()];
            final FieldInvoker[] fieldInvokers = new FieldInvoker[fieldAccessMetaList.size()];
            final int[] localIndexes = new int[fieldAccessMetaList.size()];

            Class<?> currentClass = targetClass;
            FieldInvoker currentInvoker = invokerFor(targetClass);
            // 基础 invoker 的字段从 0 重新编号；resolver 保证同一声明类的字段连续且顺序一致，
            // 因此切换到父类时局部索引归零，之后同声明类字段按出现顺序递增。
            int localIndex = 0;

            // fieldAccessList 是根据子类向上遍历的顺序
            for (int i = 0; i < fieldAccessMetaList.size(); i++) {
                final FieldAccessMeta fieldAccessMeta = fieldAccessMetaList.get(i);
                final Field field = fieldAccessMeta.field();

                final Class<?> declaringClass = field.getDeclaringClass();

                // 字段非当前类时必定是找到了父类，更新当前类、基础 invoker 与局部索引游标
                if (declaringClass != currentClass) {
                    currentClass = declaringClass;
                    currentInvoker = invokerFor(currentClass);
                    localIndex = 0;
                }

                writable[i] = fieldAccessMeta.writable();
                fieldNames[i] = field.getName();
                fieldInvokers[i] = currentInvoker;
                localIndexes[i] = localIndex;
                localIndex++;
            }

            return new FieldAccessors(fieldInvokers, fieldNames, writable, localIndexes);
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

    /**
     * 校验调用方传入的继承链统一索引。
     *
     * <p>聚合层直接接收外部索引，若先访问 {@code fieldInvokers[index]} 再判断边界，
     * 越界索引会抛 {@link ArrayIndexOutOfBoundsException}，与 {@link FieldInvoker}
     * 约定的 {@link IllegalArgumentException} 不一致；因此先校验再路由。
     *
     * @param index 调用方传入的统一索引
     * @throws IllegalArgumentException 索引为负数或不小于字段总数时抛出
     */
    private void checkIndex(int index) {
        if (index < 0 || index >= fieldNames.length) {
            throw new IllegalArgumentException(AsmUtil.INVALID_FIELD_INDEX_PREFIX + index);
        }
    }

    // 以下读写入口统一执行两步：先校验统一索引，再把统一索引转换为声明类内局部索引后转发。
    // 不能直接透传统一索引，否则父类字段会因子类字段偏移而越界或命中错误字段。
    @Override
    public Object get(int index, Object instance) {
        checkIndex(index);
        return fieldInvokers[index].get(localIndexes[index], instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        checkIndex(index);
        fieldInvokers[index].set(localIndexes[index], instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        checkIndex(index);
        return fieldInvokers[index].getByte(localIndexes[index], instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        checkIndex(index);
        return fieldInvokers[index].getShort(localIndexes[index], instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        checkIndex(index);
        return fieldInvokers[index].getInt(localIndexes[index], instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        checkIndex(index);
        return fieldInvokers[index].getLong(localIndexes[index], instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        checkIndex(index);
        return fieldInvokers[index].getFloat(localIndexes[index], instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        checkIndex(index);
        return fieldInvokers[index].getDouble(localIndexes[index], instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        checkIndex(index);
        return fieldInvokers[index].getBoolean(localIndexes[index], instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        checkIndex(index);
        return fieldInvokers[index].getChar(localIndexes[index], instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        checkIndex(index);
        fieldInvokers[index].setByte(localIndexes[index], instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        checkIndex(index);
        fieldInvokers[index].setShort(localIndexes[index], instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        checkIndex(index);
        fieldInvokers[index].setInt(localIndexes[index], instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        checkIndex(index);
        fieldInvokers[index].setLong(localIndexes[index], instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        checkIndex(index);
        fieldInvokers[index].setFloat(localIndexes[index], instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        checkIndex(index);
        fieldInvokers[index].setDouble(localIndexes[index], instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        checkIndex(index);
        fieldInvokers[index].setBoolean(localIndexes[index], instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        checkIndex(index);
        fieldInvokers[index].setChar(localIndexes[index], instance, value);
    }
}
