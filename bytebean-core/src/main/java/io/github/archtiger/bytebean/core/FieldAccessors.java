package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import io.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 字段访问器集合，聚合目标类及其父类的所有可访问字段，
 * 维护统一索引空间并委托给对应声明类的 {@link FieldInvoker} 执行读写。
 * <p>
 * 统一索引按声明类层级连续分段（{@code resolveFields} 的排序保证）；
 * 构造期固化段起点与各段基础 invoker（优先字节码、失败回退 VarHandle），
 * 转发时按段起点推导声明类内局部索引，基础 invoker 只接受局部索引。
 * <p>
 * 使用 Caffeine 弱引用缓存，目标 Class 被卸载时自动清除。
 *
 * @author archtiger
 */
public final class FieldAccessors implements FieldInvoker {

    /**
     * 全局缓存，按目标 Class 索引。Caffeine 弱引用，目标 Class 卸载时自动清除。
     */
    private static final Cache<Class<?>, Holder<FieldAccessors>> FIELD_ACCESSORS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 段 0：目标类自身声明字段的基础访问器。
     */
    private final FieldInvoker primaryInvoker;

    /**
     * 段 1：声明了字段的最近父类的基础访问器；没有父类字段时为 null。
     */
    private final FieldInvoker firstParentInvoker;

    /**
     * 段 1 的统一索引起点；没有父类字段时等于 {@link #fieldCount}，使目标类路径无需判断段数。
     */
    private final int firstParentStart;

    /**
     * 段 2..n（更上层声明类）的基础访问器；声明字段的父类不超过一个时为 null。
     */
    private final FieldInvoker[] deeperInvokers;

    /**
     * 段 2..n 的统一索引起点，与 {@link #deeperInvokers} 对齐且升序。
     */
    private final int[] deeperStarts;

    /**
     * 统一索引总数。
     */
    private final int fieldCount;

    /**
     * 字段可写标记数组，按统一索引顺序排列。
     */
    private final boolean[] writable;

    /**
     * 反射字段对象到统一索引的精确映射，键为 Field.equals 语义。
     */
    private final Map<Field, Integer> fieldIndexes;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     * 段布局在构造期固化：段 0 起点恒为 0，段起点升序，且与各段 invoker 一一对应。
     *
     * @param primaryInvoker     段 0 的基础访问器
     * @param firstParentInvoker 段 1 的基础访问器；无父类段时为 null
     * @param firstParentStart   段 1 的统一索引起点；无父类段时等于 fieldCount
     * @param deeperInvokers     段 2..n 的基础访问器；没有段 2 时为 null
     * @param deeperStarts       段 2..n 的统一索引起点
     * @param fieldCount         统一索引总数
     * @param writable           字段可写标记数组
     * @param fieldIndexes       反射字段对象到统一索引的映射
     */
    private FieldAccessors(FieldInvoker primaryInvoker,
                           FieldInvoker firstParentInvoker,
                           int firstParentStart,
                           FieldInvoker[] deeperInvokers,
                           int[] deeperStarts,
                           int fieldCount,
                           boolean[] writable,
                           Map<Field, Integer> fieldIndexes) {
        this.primaryInvoker = primaryInvoker;
        this.firstParentInvoker = firstParentInvoker;
        this.firstParentStart = firstParentStart;
        this.deeperInvokers = deeperInvokers;
        this.deeperStarts = deeperStarts;
        this.fieldCount = fieldCount;
        this.writable = writable;
        this.fieldIndexes = fieldIndexes;
    }

    /**
     * 为目标类创建 FieldAccessors 实例（有缓存）。
     * <p>
     * 解析目标类及其父类的全部可访问字段，分配统一索引空间；
     * 按字段的声明类路由到对应的基础 FieldInvoker，并校验段起点推导的局部索引与同源映射一致。
     *
     * @param targetClass 目标类，不能为 null
     * @return FieldAccessors 实例；目标类无可访问字段时返回空 Holder（Holder.empty()）
     */
    public static Holder<FieldAccessors> of(Class<?> targetClass) {
        return FIELD_ACCESSORS_CACHE.get(targetClass, k -> {
            final List<FieldAccessMeta> fieldAccessMetaList = ByteBeanMemberResolver.resolveFields(targetClass);
            if (fieldAccessMetaList.isEmpty()) {
                return Holder.empty();
            }

            final int fieldCount = fieldAccessMetaList.size();
            final boolean[] writable = new boolean[fieldCount];
            final Map<Field, Integer> fieldIndexes = new LinkedHashMap<>(fieldCount);
            final List<FieldInvoker> segmentInvokers = new ArrayList<>();
            final List<Integer> segmentStarts = new ArrayList<>();

            Class<?> currentClass = null;
            Map<String, Integer> currentLocalIndexMap = null;

            for (int i = 0; i < fieldCount; i++) {
                final FieldAccessMeta fieldAccessMeta = fieldAccessMetaList.get(i);
                final Field field = fieldAccessMeta.field();
                final Class<?> declaringClass = field.getDeclaringClass();

                // resolveFields 按声明类层级排序，同一声明类必然构成连续段
                if (declaringClass != currentClass) {
                    currentClass = declaringClass;
                    currentLocalIndexMap = localIndexMapFor(declaringClass);
                    segmentInvokers.add(invokerFor(declaringClass));
                    segmentStarts.add(i);
                }

                // 段起点推导的局部索引必须与同源映射一致，防止排序口径变化时静默读错字段
                final Integer declaredLocalIndex = currentLocalIndexMap.get(field.getName());
                if (declaredLocalIndex == null
                        || declaredLocalIndex != i - segmentStarts.get(segmentStarts.size() - 1)) {
                    throw new IllegalStateException("局部索引与统一索引段布局不一致："
                            + declaringClass.getName() + "#" + field.getName());
                }

                writable[i] = fieldAccessMeta.writable();
                fieldIndexes.put(field, i);
            }

            final int segmentCount = segmentInvokers.size();
            final boolean hasParentSegment = segmentCount > 1;
            final FieldInvoker[] deeperInvokers;
            final int[] deeperStarts;
            if (segmentCount > 2) {
                deeperInvokers = segmentInvokers.subList(2, segmentCount).toArray(new FieldInvoker[0]);
                deeperStarts = segmentStarts.subList(2, segmentCount).stream()
                        .mapToInt(Integer::intValue)
                        .toArray();
            } else {
                deeperInvokers = null;
                deeperStarts = null;
            }

            return Holder.of(new FieldAccessors(
                    segmentInvokers.get(0),
                    hasParentSegment ? segmentInvokers.get(1) : null,
                    hasParentSegment ? segmentStarts.get(1) : fieldCount,
                    deeperInvokers,
                    deeperStarts,
                    fieldCount,
                    writable,
                    Collections.unmodifiableMap(fieldIndexes)));
        });
    }

    // 建立声明类内「字段名 → 局部索引」映射，口径必须与基础 invoker 一致；用于构造期校验段起点推导
    private static Map<String, Integer> localIndexMapFor(Class<?> declaringClass) {
        final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(declaringClass)
                .stream()
                .filter(meta -> meta.field().getDeclaringClass() == declaringClass)
                .toList();

        final Map<String, Integer> localIndexMap = new LinkedHashMap<>(fields.size());
        for (int i = 0; i < fields.size(); i++) {
            localIndexMap.put(fields.get(i).field().getName(), i);
        }
        return Collections.unmodifiableMap(localIndexMap);
    }

    // 优先 ByteCode，生成失败回退 VarHandle
    private static FieldInvoker invokerFor(Class<?> declaringClass) {
        final FieldInvoker byteCode = FieldByteCodeInvoker.of(declaringClass);
        return Objects.requireNonNullElseGet(byteCode, () -> FieldVarHandleInvoker.of(declaringClass));
    }

    /**
     * 按字段名获取字段索引
     *
     * @param fieldName 字段名，不能为 null
     * @return 字段索引，若不存在则返回 -1
     * @throws NullPointerException fieldName 为 null
     */
    public int getterIndexOfName(String fieldName) {
        Objects.requireNonNull(fieldName, "fieldName must not be null");

        for (Map.Entry<Field, Integer> entry : fieldIndexes.entrySet()) {
            if (entry.getKey().getName().equals(fieldName)) {
                return entry.getValue();
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按字段名获取字段设置器索引
     *
     * @param fieldName 字段名，不能为 null
     * @return 字段设置器索引，若不存在则返回 -1
     * @throws NullPointerException fieldName 为 null
     */
    public int setterIndexOfName(String fieldName) {
        Objects.requireNonNull(fieldName, "fieldName must not be null");
        for (Map.Entry<Field, Integer> entry : fieldIndexes.entrySet()) {
            if (writable[entry.getValue()] && entry.getKey().getName().equals(fieldName)) {
                return entry.getValue();
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按字段名与字段声明类型精确获取字段索引。
     *
     * @param fieldName 字段名，不能为 null
     * @param fieldType 字段声明类型，不能为 null
     * @return 匹配的统一索引；名称或类型不符时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException fieldName 或 fieldType 为 null
     */
    public int getterIndexOfNameAndType(String fieldName, Class<?> fieldType) {
        return indexOfNameAndType(fieldName, fieldType, false);
    }

    /**
     * 按字段名与字段声明类型精确获取可写字段索引。
     *
     * @param fieldName 字段名，不能为 null
     * @param fieldType 字段声明类型，不能为 null
     * @return 匹配的统一索引；名称或类型不符、字段不可写时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException fieldName 或 fieldType 为 null
     */
    public int setterIndexOfNameAndType(String fieldName, Class<?> fieldType) {
        return indexOfNameAndType(fieldName, fieldType, true);
    }

    // 名称与类型同时精确匹配，类型按 Class 引用相等判定
    private int indexOfNameAndType(String fieldName, Class<?> fieldType, boolean requireWritable) {
        Objects.requireNonNull(fieldName, "fieldName must not be null");
        Objects.requireNonNull(fieldType, "fieldType must not be null");

        for (Map.Entry<Field, Integer> entry : fieldIndexes.entrySet()) {
            final Field field = entry.getKey();
            final int index = entry.getValue();
            if (field.getName().equals(fieldName)
                    && field.getType() == fieldType
                    && (!requireWritable || writable[index])) {
                return index;
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按反射字段对象精确获取字段索引。
     *
     * @param field 目标字段，不能为 null
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException field 为 null
     */
    public int getterIndexOfField(Field field) {
        Objects.requireNonNull(field, "field must not be null");
        final Integer index = fieldIndexes.get(field);
        return index == null ? ExceptionCode.INVALID_INDEX : index;
    }

    /**
     * 按反射字段对象精确获取可写字段索引。
     *
     * @param field 目标字段，不能为 null
     * @return 匹配的统一索引；字段不存在或不可写时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException field 为 null
     */
    public int setterIndexOfField(Field field) {
        Objects.requireNonNull(field, "field must not be null");
        final Integer index = fieldIndexes.get(field);
        if (index == null || !writable[index]) {
            return ExceptionCode.INVALID_INDEX;
        }
        return index;
    }

    // 校验统一索引边界
    private void checkIndex(int index) {
        if (index < 0 || index >= fieldCount) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
        }
    }

    // 段 2..n 起点升序，从最高段向下扫描；返回段数组下标，落在段 1 时返回 -1
    private int deeperSegment(int index) {
        for (int segment = deeperStarts.length - 1; segment >= 0; segment--) {
            if (index >= deeperStarts[segment]) {
                return segment;
            }
        }
        return -1;
    }

    // 路由：目标类段 → 第一个父类段（标量比较）→ 更上层段表（仅深层继承使用）
    @Override
    public Object get(int index, Object instance) {
        checkIndex(index);
        if (index < firstParentStart) {
            return primaryInvoker.get(index, instance);
        }
        if (deeperInvokers == null) {
            return firstParentInvoker.get(index - firstParentStart, instance);
        }
        final int segment = deeperSegment(index);
        return segment < 0
                ? firstParentInvoker.get(index - firstParentStart, instance)
                : deeperInvokers[segment].get(index - deeperStarts[segment], instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        checkIndex(index);
        if (index < firstParentStart) {
            primaryInvoker.set(index, instance, value);
            return;
        }
        if (deeperInvokers == null) {
            firstParentInvoker.set(index - firstParentStart, instance, value);
            return;
        }
        final int segment = deeperSegment(index);
        if (segment < 0) {
            firstParentInvoker.set(index - firstParentStart, instance, value);
            return;
        }
        deeperInvokers[segment].set(index - deeperStarts[segment], instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        checkIndex(index);
        if (index < firstParentStart) {
            return primaryInvoker.getByte(index, instance);
        }
        if (deeperInvokers == null) {
            return firstParentInvoker.getByte(index - firstParentStart, instance);
        }
        final int segment = deeperSegment(index);
        return segment < 0
                ? firstParentInvoker.getByte(index - firstParentStart, instance)
                : deeperInvokers[segment].getByte(index - deeperStarts[segment], instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        checkIndex(index);
        if (index < firstParentStart) {
            return primaryInvoker.getShort(index, instance);
        }
        if (deeperInvokers == null) {
            return firstParentInvoker.getShort(index - firstParentStart, instance);
        }
        final int segment = deeperSegment(index);
        return segment < 0
                ? firstParentInvoker.getShort(index - firstParentStart, instance)
                : deeperInvokers[segment].getShort(index - deeperStarts[segment], instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        checkIndex(index);
        if (index < firstParentStart) {
            return primaryInvoker.getInt(index, instance);
        }
        if (deeperInvokers == null) {
            return firstParentInvoker.getInt(index - firstParentStart, instance);
        }
        final int segment = deeperSegment(index);
        return segment < 0
                ? firstParentInvoker.getInt(index - firstParentStart, instance)
                : deeperInvokers[segment].getInt(index - deeperStarts[segment], instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        checkIndex(index);
        if (index < firstParentStart) {
            return primaryInvoker.getLong(index, instance);
        }
        if (deeperInvokers == null) {
            return firstParentInvoker.getLong(index - firstParentStart, instance);
        }
        final int segment = deeperSegment(index);
        return segment < 0
                ? firstParentInvoker.getLong(index - firstParentStart, instance)
                : deeperInvokers[segment].getLong(index - deeperStarts[segment], instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        checkIndex(index);
        if (index < firstParentStart) {
            return primaryInvoker.getFloat(index, instance);
        }
        if (deeperInvokers == null) {
            return firstParentInvoker.getFloat(index - firstParentStart, instance);
        }
        final int segment = deeperSegment(index);
        return segment < 0
                ? firstParentInvoker.getFloat(index - firstParentStart, instance)
                : deeperInvokers[segment].getFloat(index - deeperStarts[segment], instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        checkIndex(index);
        if (index < firstParentStart) {
            return primaryInvoker.getDouble(index, instance);
        }
        if (deeperInvokers == null) {
            return firstParentInvoker.getDouble(index - firstParentStart, instance);
        }
        final int segment = deeperSegment(index);
        return segment < 0
                ? firstParentInvoker.getDouble(index - firstParentStart, instance)
                : deeperInvokers[segment].getDouble(index - deeperStarts[segment], instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        checkIndex(index);
        if (index < firstParentStart) {
            return primaryInvoker.getBoolean(index, instance);
        }
        if (deeperInvokers == null) {
            return firstParentInvoker.getBoolean(index - firstParentStart, instance);
        }
        final int segment = deeperSegment(index);
        return segment < 0
                ? firstParentInvoker.getBoolean(index - firstParentStart, instance)
                : deeperInvokers[segment].getBoolean(index - deeperStarts[segment], instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        checkIndex(index);
        if (index < firstParentStart) {
            return primaryInvoker.getChar(index, instance);
        }
        if (deeperInvokers == null) {
            return firstParentInvoker.getChar(index - firstParentStart, instance);
        }
        final int segment = deeperSegment(index);
        return segment < 0
                ? firstParentInvoker.getChar(index - firstParentStart, instance)
                : deeperInvokers[segment].getChar(index - deeperStarts[segment], instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        checkIndex(index);
        if (index < firstParentStart) {
            primaryInvoker.setByte(index, instance, value);
            return;
        }
        if (deeperInvokers == null) {
            firstParentInvoker.setByte(index - firstParentStart, instance, value);
            return;
        }
        final int segment = deeperSegment(index);
        if (segment < 0) {
            firstParentInvoker.setByte(index - firstParentStart, instance, value);
            return;
        }
        deeperInvokers[segment].setByte(index - deeperStarts[segment], instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        checkIndex(index);
        if (index < firstParentStart) {
            primaryInvoker.setShort(index, instance, value);
            return;
        }
        if (deeperInvokers == null) {
            firstParentInvoker.setShort(index - firstParentStart, instance, value);
            return;
        }
        final int segment = deeperSegment(index);
        if (segment < 0) {
            firstParentInvoker.setShort(index - firstParentStart, instance, value);
            return;
        }
        deeperInvokers[segment].setShort(index - deeperStarts[segment], instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        checkIndex(index);
        if (index < firstParentStart) {
            primaryInvoker.setInt(index, instance, value);
            return;
        }
        if (deeperInvokers == null) {
            firstParentInvoker.setInt(index - firstParentStart, instance, value);
            return;
        }
        final int segment = deeperSegment(index);
        if (segment < 0) {
            firstParentInvoker.setInt(index - firstParentStart, instance, value);
            return;
        }
        deeperInvokers[segment].setInt(index - deeperStarts[segment], instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        checkIndex(index);
        if (index < firstParentStart) {
            primaryInvoker.setLong(index, instance, value);
            return;
        }
        if (deeperInvokers == null) {
            firstParentInvoker.setLong(index - firstParentStart, instance, value);
            return;
        }
        final int segment = deeperSegment(index);
        if (segment < 0) {
            firstParentInvoker.setLong(index - firstParentStart, instance, value);
            return;
        }
        deeperInvokers[segment].setLong(index - deeperStarts[segment], instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        checkIndex(index);
        if (index < firstParentStart) {
            primaryInvoker.setFloat(index, instance, value);
            return;
        }
        if (deeperInvokers == null) {
            firstParentInvoker.setFloat(index - firstParentStart, instance, value);
            return;
        }
        final int segment = deeperSegment(index);
        if (segment < 0) {
            firstParentInvoker.setFloat(index - firstParentStart, instance, value);
            return;
        }
        deeperInvokers[segment].setFloat(index - deeperStarts[segment], instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        checkIndex(index);
        if (index < firstParentStart) {
            primaryInvoker.setDouble(index, instance, value);
            return;
        }
        if (deeperInvokers == null) {
            firstParentInvoker.setDouble(index - firstParentStart, instance, value);
            return;
        }
        final int segment = deeperSegment(index);
        if (segment < 0) {
            firstParentInvoker.setDouble(index - firstParentStart, instance, value);
            return;
        }
        deeperInvokers[segment].setDouble(index - deeperStarts[segment], instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        checkIndex(index);
        if (index < firstParentStart) {
            primaryInvoker.setBoolean(index, instance, value);
            return;
        }
        if (deeperInvokers == null) {
            firstParentInvoker.setBoolean(index - firstParentStart, instance, value);
            return;
        }
        final int segment = deeperSegment(index);
        if (segment < 0) {
            firstParentInvoker.setBoolean(index - firstParentStart, instance, value);
            return;
        }
        deeperInvokers[segment].setBoolean(index - deeperStarts[segment], instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        checkIndex(index);
        if (index < firstParentStart) {
            primaryInvoker.setChar(index, instance, value);
            return;
        }
        if (deeperInvokers == null) {
            firstParentInvoker.setChar(index - firstParentStart, instance, value);
            return;
        }
        final int segment = deeperSegment(index);
        if (segment < 0) {
            firstParentInvoker.setChar(index - firstParentStart, instance, value);
            return;
        }
        deeperInvokers[segment].setChar(index - deeperStarts[segment], instance, value);
    }
}