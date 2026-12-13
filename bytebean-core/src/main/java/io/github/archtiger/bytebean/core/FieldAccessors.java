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
import java.util.*;

/**
 * 字段访问器集合，聚合目标类及其父类的所有可访问字段，
 * 维护统一索引空间并委托给对应声明类的 {@link FieldInvoker} 执行读写。
 * <p>
 * 内部将统一索引映射到具体声明类的基础 invoker（优先字节码、失败回退 VarHandle），
 * 调用方传入继承链统一索引，基础 invoker 只接受声明类内局部索引；
 * 本类在转发前完成「统一索引 → 声明类 + 局部索引」的转换。
 * 统一索引落在当前类字段前缀段时局部索引与统一索引相同，直接转发而不再查路由数组。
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
     * 按字段声明类路由的基础访问器数组，同一声明类的字段共享同一个 invoker 实例。
     */
    private final FieldInvoker[] fieldInvokers;

    /** 声明类总数，等于 fieldInvokers.length，缓存以避免每次 arraylength。 */
    private final int totalCount;

    /**
     * 当前类（primary 段）专用 invoker。
     * 构造时按实际类型分别存进 primaryByteCode（99% 情况）或 primaryVarHandle（回退），
     * hot path 用具体类而非接口调用，JIT 可生成 invokespecial 跳过虚表查找。
     * 两个字段必有一个非 null，由 primaryIsByteCode 标志位指示。
     */
    private final FieldByteCodeInvoker primaryByteCode;
    private final FieldVarHandleInvoker primaryVarHandle;

    /** primary invoker 是否为字节码实现；JIT 对 final 字段常量传播后折叠分支。 */
    private final boolean primaryIsByteCode;

    /**
     * 当前类声明的字段数，即统一索引前缀段长度。
     */
    private final int primaryCount;

    /**
     * 所有字段均来自当前类（primaryCount == totalCount），isPrimaryIndex 恒返回 true。
     * 无继承的常规业务类命中此路径，JIT 常量传播后短路条件消失，直接走 primary 分支。
     */
    private final boolean primaryFastPath;

    /**
     * 当前类无任何字段（primaryCount == 0），全靠父类，isPrimaryIndex 恒返回 false。
     */
    private final boolean inheritedOnly;

    /**
     * 字段可写标记数组，按统一索引顺序排列。
     */
    private final boolean[] writable;

    /**
     * 统一索引对应的声明类内局部索引数组，与 {@link #fieldInvokers} 配套使用。
     */
    private final int[] localIndexes;

    /**
     * 反射字段对象到统一索引的精确映射，键为 Field.equals 语义。
     */
    private final Map<Field, Integer> fieldIndexes;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     * 三份并行数组下标必须严格对齐，字段对象映射与并行数组指向同一索引空间。
     *
     * @param fieldInvokers 按字段声明类路由的基础访问器数组
     * @param primaryCount  当前类声明的字段数
     * @param writable      字段可写标记数组
     * @param localIndexes  声明类内局部索引数组
     * @param fieldIndexes  反射字段对象到统一索引的映射
     */
    private FieldAccessors(FieldInvoker[] fieldInvokers,
                           int primaryCount,
                           boolean[] writable,
                           int[] localIndexes,
                           Map<Field, Integer> fieldIndexes) {
        this.fieldInvokers = fieldInvokers;
        this.totalCount = fieldInvokers.length;

        // primary invoker 按具体类型分别存储，hot path 走 invokespecial
        final FieldInvoker rawPrimary = fieldInvokers[0];
        if (rawPrimary instanceof FieldByteCodeInvoker) {
            this.primaryByteCode = (FieldByteCodeInvoker) rawPrimary;
            this.primaryVarHandle = null;
            this.primaryIsByteCode = true;
        } else {
            this.primaryByteCode = null;
            this.primaryVarHandle = (FieldVarHandleInvoker) rawPrimary;
            this.primaryIsByteCode = false;
        }

        this.primaryCount = primaryCount;
        this.primaryFastPath = primaryCount == this.totalCount;
        this.inheritedOnly = primaryCount == 0;
        this.writable = writable;
        this.localIndexes = localIndexes;
        this.fieldIndexes = fieldIndexes;
    }

    /**
     * 为目标类创建 FieldAccessors 实例（有缓存）。
     * <p>
     * 解析目标类及其父类的全部可访问字段，分配统一索引空间；
     * 按字段的声明类路由到对应的基础 FieldInvoker，记录每个统一索引在该声明类内的局部索引。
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

            final boolean[] writable = new boolean[fieldAccessMetaList.size()];
            final FieldInvoker[] fieldInvokers = new FieldInvoker[fieldAccessMetaList.size()];
            final int[] localIndexes = new int[fieldAccessMetaList.size()];
            final Map<Field, Integer> fieldIndexes = new LinkedHashMap<>(fieldAccessMetaList.size());
            final Map<Class<?>, Map<String, Integer>> localIndexMaps = new LinkedHashMap<>();

            int primaryCount = 0;
            while (primaryCount < fieldAccessMetaList.size()
                    && fieldAccessMetaList.get(primaryCount).field().getDeclaringClass() == targetClass) {
                primaryCount++;
            }

            Class<?> currentClass = targetClass;
            FieldInvoker currentInvoker = invokerFor(targetClass);

            for (int i = 0; i < fieldAccessMetaList.size(); i++) {
                final FieldAccessMeta fieldAccessMeta = fieldAccessMetaList.get(i);
                final Field field = fieldAccessMeta.field();
                final Class<?> declaringClass = field.getDeclaringClass();

                if (declaringClass != currentClass) {
                    currentClass = declaringClass;
                    currentInvoker = invokerFor(currentClass);
                }

                final Integer localIndex = localIndexMaps
                        .computeIfAbsent(declaringClass, FieldAccessors::localIndexMapFor)
                        .get(field.getName());
                if (localIndex == null) {
                    throw new IllegalStateException("无法定位字段 " + declaringClass.getName()
                            + "#" + field.getName() + " 的声明类内局部索引");
                }

                writable[i] = fieldAccessMeta.writable();
                fieldInvokers[i] = currentInvoker;
                localIndexes[i] = localIndex;
                fieldIndexes.put(field, i);
            }

            return Holder.of(new FieldAccessors(fieldInvokers, primaryCount,
                    writable, localIndexes, Collections.unmodifiableMap(fieldIndexes)));
        });
    }

    // 建立声明类内「字段名 → 局部索引」映射，口径必须与基础 invoker 一致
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

    // 上界检查保护自身路由数组访问；totalCount 缓存避免每次 arraylength；
    // primaryFastPath / inheritedOnly 由构造期算好，JIT 常量传播后短路条件消失
    private boolean isPrimaryIndex(int index) {
        if (index >= totalCount) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
        }
        if (primaryFastPath) {
            return true;
        }
        if (inheritedOnly) {
            return false;
        }
        return index < primaryCount;
    }

    @Override
    public Object get(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.get(index, instance);
            }
            return primaryVarHandle.get(index, instance);
        }
        return fieldInvokers[index].get(localIndexes[index], instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                primaryByteCode.set(index, instance, value);
            } else {
                primaryVarHandle.set(index, instance, value);
            }
            return;
        }
        fieldInvokers[index].set(localIndexes[index], instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.getByte(index, instance);
            }
            return primaryVarHandle.getByte(index, instance);
        }
        return fieldInvokers[index].getByte(localIndexes[index], instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.getShort(index, instance);
            }
            return primaryVarHandle.getShort(index, instance);
        }
        return fieldInvokers[index].getShort(localIndexes[index], instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.getInt(index, instance);
            }
            return primaryVarHandle.getInt(index, instance);
        }
        return fieldInvokers[index].getInt(localIndexes[index], instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.getLong(index, instance);
            }
            return primaryVarHandle.getLong(index, instance);
        }
        return fieldInvokers[index].getLong(localIndexes[index], instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.getFloat(index, instance);
            }
            return primaryVarHandle.getFloat(index, instance);
        }
        return fieldInvokers[index].getFloat(localIndexes[index], instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.getDouble(index, instance);
            }
            return primaryVarHandle.getDouble(index, instance);
        }
        return fieldInvokers[index].getDouble(localIndexes[index], instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.getBoolean(index, instance);
            }
            return primaryVarHandle.getBoolean(index, instance);
        }
        return fieldInvokers[index].getBoolean(localIndexes[index], instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.getChar(index, instance);
            }
            return primaryVarHandle.getChar(index, instance);
        }
        return fieldInvokers[index].getChar(localIndexes[index], instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                primaryByteCode.setByte(index, instance, value);
            } else {
                primaryVarHandle.setByte(index, instance, value);
            }
            return;
        }
        fieldInvokers[index].setByte(localIndexes[index], instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                primaryByteCode.setShort(index, instance, value);
            } else {
                primaryVarHandle.setShort(index, instance, value);
            }
            return;
        }
        fieldInvokers[index].setShort(localIndexes[index], instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                primaryByteCode.setInt(index, instance, value);
            } else {
                primaryVarHandle.setInt(index, instance, value);
            }
            return;
        }
        fieldInvokers[index].setInt(localIndexes[index], instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                primaryByteCode.setLong(index, instance, value);
            } else {
                primaryVarHandle.setLong(index, instance, value);
            }
            return;
        }
        fieldInvokers[index].setLong(localIndexes[index], instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                primaryByteCode.setFloat(index, instance, value);
            } else {
                primaryVarHandle.setFloat(index, instance, value);
            }
            return;
        }
        fieldInvokers[index].setFloat(localIndexes[index], instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                primaryByteCode.setDouble(index, instance, value);
            } else {
                primaryVarHandle.setDouble(index, instance, value);
            }
            return;
        }
        fieldInvokers[index].setDouble(localIndexes[index], instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                primaryByteCode.setBoolean(index, instance, value);
            } else {
                primaryVarHandle.setBoolean(index, instance, value);
            }
            return;
        }
        fieldInvokers[index].setBoolean(localIndexes[index], instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                primaryByteCode.setChar(index, instance, value);
            } else {
                primaryVarHandle.setChar(index, instance, value);
            }
            return;
        }
        fieldInvokers[index].setChar(localIndexes[index], instance, value);
    }
}