package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import io.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.support.utils.AccessCapability;
import io.github.archtiger.bytebean.core.support.utils.ClassCache;

import java.lang.reflect.Field;
import java.util.*;

/**
 * 字段访问器集合，聚合目标类及其父类的所有可访问字段，
 * 维护统一索引空间并委托给对应声明类的 {@link RawFieldInvoker} 执行读写。
 * <p>
 * 内部将统一索引映射到具体声明类的基础 invoker（优先字节码、失败回退 VarHandle），
 * 调用方传入继承链统一索引，基础 invoker 只接受声明类内局部索引；
 * 本类在转发前完成「统一索引 → 声明类 + 局部索引」的转换。
 * 统一索引落在当前类字段前缀段时局部索引与统一索引相同，直接转发而不再查路由数组；
 * 全部字段均由当前类声明时连前缀段判断也跳过，越界由基础 invoker 的 checkIndex 兜底。
 * <p>
 * 使用按类的两层缓存（{@link ClassCache}）：L1 有界强引用保证实例身份稳定，L2 弱引用允许 Class 卸载。
 *
 * @author archtiger
 */
public final class FieldAccessors implements FieldInvoker {

    /**
     * 全局缓存，按目标类索引。L1 强引用有界，L2 弱键弱值随 Class 卸载回收。
     */
    private static final ClassCache<Holder<FieldAccessors>> FIELD_ACCESSORS_CACHE =
            new ClassCache<>(FieldAccessors::build);

    /**
     * 按字段声明类路由的基础访问器数组，同一声明类的字段共享同一个 invoker 实例。
     */
    private final RawFieldInvoker[] fieldInvokers;

    /**
     * 声明类总数，等于 fieldInvokers.length，缓存以避免每次 arraylength。
     */
    private final int totalCount;

    /**
     * 当前类（primary 段）专用 invoker，等于 fieldInvokers[0]，用固定偏移的 getfield 替代 aaload。
     */
    private final RawFieldInvoker primaryInvoker;

    /**
     * primary 前缀段的统一索引上界，构造期由 primaryCount 折叠三态而来：
     * 全 primary 时等于 totalCount，全继承时为 0，混合时为当前类字段数。
     * 热路径只需与它做一次比较，不依赖 JIT 对布尔标记的常量传播。
     */
    private final int primaryLimit;

    /**
     * 全部字段均由当前类声明（primaryLimit == totalCount），热路径跳过 isPrimaryIndex 直接转发。
     * 越界索引由基础 invoker 的 checkIndex 以同一消息前缀抛出，异常行为不变。
     */
    private final boolean directPrimary;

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
     * 字段名到同名字段槽位的只读映射，槽位按统一索引升序排列，首元素即按名查询的首命中。
     * 构建期固化类型与可写性，使按名查询不再回调反射、也不随字段总数线性增长。
     */
    private final Map<String, FieldSlot[]> slotsByName;

    /**
     * 统一索引对应的字段名数组，供 {@link #fieldNameOf(int)} 反查；只存名称，不持有 {@code Field} 引用。
     */
    private final String[] fieldNames;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     * 三份并行数组下标必须严格对齐，字段对象映射与并行数组指向同一索引空间。
     *
     * @param fieldInvokers 按字段声明类路由的基础访问器数组
     * @param primaryCount  当前类声明的字段数，折叠为 primary 前缀段上界
     * @param writable      字段可写标记数组
     * @param localIndexes  声明类内局部索引数组
     * @param fieldIndexes  反射字段对象到统一索引的映射
     * @param fieldNames    统一索引对应的字段名数组
     */
    private FieldAccessors(RawFieldInvoker[] fieldInvokers,
                           int primaryCount,
                           boolean[] writable,
                           int[] localIndexes,
                           Map<Field, Integer> fieldIndexes,
                           String[] fieldNames) {
        this.fieldInvokers = fieldInvokers;
        this.totalCount = fieldInvokers.length;
        this.primaryInvoker = fieldInvokers[0];
        this.primaryLimit = primaryCount;
        this.directPrimary = primaryCount == this.totalCount;
        this.writable = writable;
        this.localIndexes = localIndexes;
        this.fieldIndexes = fieldIndexes;
        this.fieldNames = fieldNames;
        this.slotsByName = buildSlotsByName(fieldIndexes, writable);
    }

    /**
     * 为目标类创建 FieldAccessors 实例（有缓存）。
     * <p>
     * 解析目标类及其父类的全部可访问字段，分配统一索引空间；
     * 按字段的声明类路由到对应的基础 {@link RawFieldInvoker}，记录每个统一索引在该声明类内的局部索引。
     * 某个声明类建立不了基础 invoker 时跳过该声明类的字段，其余成员仍可用且索引保持连续。
     *
     * @param targetClass 目标类，不能为 null
     * @return FieldAccessors 实例；目标类无可访问字段时返回空 Holder（Holder.empty()）
     */
    public static Holder<FieldAccessors> of(Class<?> targetClass) {
        return FIELD_ACCESSORS_CACHE.get(targetClass);
    }

    private static Holder<FieldAccessors> build(Class<?> targetClass) {
        final List<FieldAccessMeta> resolvedFields = ByteBeanMemberResolver.resolveFields(targetClass);
        if (AccessCapability.levelOf(targetClass) == AccessCapability.Level.NONE) {
            return Holder.empty();
        }

        // 先按访问能力裁剪成员再分配统一索引，索引保持连续；PRIVATE 声明类的成员全部保留
        final List<FieldAccessMeta> resolved = resolvedFields.stream()
                .filter(meta -> AccessCapability.isUsable(meta.field()))
                .toList();
        if (resolved.isEmpty()) {
            return Holder.empty();
        }

        // 声明类建立不了基础 invoker 时跳过其成员，避免单个 JDK 声明类的失败拖垮整个访问器
        final Map<Class<?>, RawFieldInvoker> invokersByClass = new LinkedHashMap<>();
        final Map<Class<?>, Map<String, Integer>> localIndexMaps = new LinkedHashMap<>();
        final List<FieldAccessMeta> fieldAccessMetaList = new ArrayList<>(resolved.size());
        for (FieldAccessMeta meta : resolved) {
            final Class<?> declaringClass = meta.field().getDeclaringClass();
            if (!invokersByClass.containsKey(declaringClass)) {
                invokersByClass.put(declaringClass, invokerFor(declaringClass));
            }
            if (invokersByClass.get(declaringClass) == null) {
                continue;
            }
            if (!localIndexMaps.computeIfAbsent(declaringClass, FieldAccessors::localIndexMapFor)
                    .containsKey(meta.field().getName())) {
                continue;
            }
            fieldAccessMetaList.add(meta);
        }
        if (fieldAccessMetaList.isEmpty()) {
            return Holder.empty();
        }
            // 声明类建立不了基础 invoker 时跳过其成员，避免单个 JDK 声明类的失败拖垮整个访问器
            final Map<Class<?>, FieldInvoker> invokersByClass = new LinkedHashMap<>();
            final Map<Class<?>, Map<Field, Integer>> localIndexMaps = new LinkedHashMap<>();
            final List<FieldAccessMeta> fieldAccessMetaList = new ArrayList<>(resolved.size());
            for (FieldAccessMeta meta : resolved) {
                final Class<?> declaringClass = meta.field().getDeclaringClass();
                if (!invokersByClass.containsKey(declaringClass)) {
                    invokersByClass.put(declaringClass, invokerFor(declaringClass));
                }
                if (invokersByClass.get(declaringClass) == null) {
                    continue;
                }
                if (!localIndexMaps.computeIfAbsent(declaringClass, FieldAccessors::localIndexMapFor)
                        .containsKey(meta.field())) {
                    continue;
                }
                fieldAccessMetaList.add(meta);
            }
            if (fieldAccessMetaList.isEmpty()) {
                return Holder.empty();
            }

        final int fieldCount = fieldAccessMetaList.size();
        final boolean[] writable = new boolean[fieldCount];
        final RawFieldInvoker[] fieldInvokers = new RawFieldInvoker[fieldCount];
        final int[] localIndexes = new int[fieldCount];
        final String[] fieldNames = new String[fieldCount];
        final Map<Field, Integer> fieldIndexes = new LinkedHashMap<>(fieldCount);

        int primaryCount = 0;
        while (primaryCount < fieldCount
                && fieldAccessMetaList.get(primaryCount).field().getDeclaringClass() == targetClass) {
            primaryCount++;
        }

        for (int i = 0; i < fieldCount; i++) {
            final FieldAccessMeta fieldAccessMeta = fieldAccessMetaList.get(i);
            final Field field = fieldAccessMeta.field();
            final Class<?> declaringClass = field.getDeclaringClass();

            writable[i] = fieldAccessMeta.writable();
            fieldInvokers[i] = invokersByClass.get(declaringClass);
            localIndexes[i] = localIndexMaps.get(declaringClass).get(field.getName());
            fieldNames[i] = field.getName();
            fieldIndexes.put(field, i);
        }
                writable[i] = fieldAccessMeta.writable();
                fieldInvokers[i] = invokersByClass.get(declaringClass);
                localIndexes[i] = localIndexMaps.get(declaringClass).get(field);
                fieldNames[i] = field.getName();
                fieldIndexes.put(field, i);
            }

        return Holder.of(new FieldAccessors(fieldInvokers, primaryCount,
                writable, localIndexes, Collections.unmodifiableMap(fieldIndexes), fieldNames));
    }

    // 以 Field 为键区分同名不同描述符字段；过滤与排序口径必须与基础 invoker 一致
    private static Map<Field, Integer> localIndexMapFor(Class<?> declaringClass) {
        final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(declaringClass)
                .stream()
                .filter(meta -> meta.field().getDeclaringClass() == declaringClass)
                .filter(meta -> AccessCapability.isUsable(meta.field()))
                .toList();

        final Map<Field, Integer> localIndexMap = new LinkedHashMap<>(fields.size());
        for (int i = 0; i < fields.size(); i++) {
            localIndexMap.put(fields.get(i).field(), i);
        }
        return Collections.unmodifiableMap(localIndexMap);
    }

    // 优先 ByteCode，生成失败回退 VarHandle；无私有访问权时直接用 publicLookup 句柄，不生成字节码。
    // 拿不到 public 句柄时返回 null，由 of() 跳过该声明类的成员，不让单个 JDK 声明类拖垮整体构建
    private static RawFieldInvoker invokerFor(Class<?> declaringClass) {
        if (AccessCapability.levelOf(declaringClass) == AccessCapability.Level.PUBLIC_ONLY) {
            return FieldVarHandleInvoker.tryOf(declaringClass, true);
        }
        final RawFieldInvoker byteCode = FieldByteCodeInvoker.of(declaringClass);
        return Objects.requireNonNullElseGet(byteCode, () -> FieldVarHandleInvoker.of(declaringClass));
    }

    // ══════════════════════════════════════════════════════════════
    // 索引查询
    // ══════════════════════════════════════════════════════════════

    /**
     * 单字段查询槽位：类型、统一索引与可写标记在构建期固化，查询期不再回调反射。
     *
     * @param type     字段声明类型
     * @param index    统一索引
     * @param writable 字段是否可写
     */
    private record FieldSlot(Class<?> type, int index, boolean writable) {
    }

    // 按字段名归组；fieldIndexes 的迭代顺序即统一索引顺序，故同名槽位天然按索引升序
    private static Map<String, FieldSlot[]> buildSlotsByName(Map<Field, Integer> fieldIndexes, boolean[] writable) {
        final Map<String, List<FieldSlot>> building = new LinkedHashMap<>();
        for (Map.Entry<Field, Integer> entry : fieldIndexes.entrySet()) {
            final Field field = entry.getKey();
            final int index = entry.getValue();
            building.computeIfAbsent(field.getName(), key -> new ArrayList<>(2))
                    .add(new FieldSlot(field.getType(), index, writable[index]));
        }

        final Map<String, FieldSlot[]> slotsByName = new LinkedHashMap<>(building.size() * 2);
        building.forEach((name, slots) -> slotsByName.put(name, slots.toArray(new FieldSlot[0])));
        return Collections.unmodifiableMap(slotsByName);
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

        final FieldSlot[] slots = slotsByName.get(fieldName);
        return slots == null ? ExceptionCode.INVALID_INDEX : slots[0].index();
    }

    /**
     * 返回统一索引对应的字段名，与 {@link #getterIndexOfName(String)} 互逆。
     * <p>
     * 父子同名字段各自返回自身名称；供调用方把索引空间转成「名称 → 索引」表。
     *
     * @param index 统一索引，须在 [0, 字段总数) 内
     * @return 该索引上的字段名
     * @throws IllegalArgumentException 索引越界
     */
    public String fieldNameOf(int index) {
        if (index < 0 || index >= fieldNames.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
        }
        return fieldNames[index];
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

        final FieldSlot[] slots = slotsByName.get(fieldName);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (FieldSlot slot : slots) {
            if (slot.writable()) {
                return slot.index();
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

        final FieldSlot[] slots = slotsByName.get(fieldName);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (FieldSlot slot : slots) {
            if (slot.type() == fieldType && (!requireWritable || slot.writable())) {
                return slot.index();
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

    // 仅 directPrimary 为 false 时进入：上界检查保护自身路由数组访问，totalCount 缓存避免每次 arraylength；
    // 三态折叠为与 primaryLimit 的单次比较，负数索引恒落在 primary 分支，由基础 invoker 的 checkIndex 兜底
    private boolean isPrimaryIndex(int index) {
        if (index >= totalCount) {
            throw invalidFieldIndex(index);
        }
        return index < primaryLimit;
    }

    // 异常构造走冷路径，保持 isPrimaryIndex 体积稳定可内联
    private static IllegalArgumentException invalidFieldIndex(int index) {
        return new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
    }

    @Override
    public Object get(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.get(index, instance);
        }
        return fieldInvokers[index].get(localIndexes[index], instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        if (directPrimary || isPrimaryIndex(index)) {
            primaryInvoker.set(index, instance, value);
            return;
        }
        fieldInvokers[index].set(localIndexes[index], instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.getByte(index, instance);
        }
        return fieldInvokers[index].getByte(localIndexes[index], instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.getShort(index, instance);
        }
        return fieldInvokers[index].getShort(localIndexes[index], instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.getInt(index, instance);
        }
        return fieldInvokers[index].getInt(localIndexes[index], instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.getLong(index, instance);
        }
        return fieldInvokers[index].getLong(localIndexes[index], instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.getFloat(index, instance);
        }
        return fieldInvokers[index].getFloat(localIndexes[index], instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.getDouble(index, instance);
        }
        return fieldInvokers[index].getDouble(localIndexes[index], instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.getBoolean(index, instance);
        }
        return fieldInvokers[index].getBoolean(localIndexes[index], instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.getChar(index, instance);
        }
        return fieldInvokers[index].getChar(localIndexes[index], instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        if (directPrimary || isPrimaryIndex(index)) {
            primaryInvoker.setByte(index, instance, value);
            return;
        }
        fieldInvokers[index].setByte(localIndexes[index], instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        if (directPrimary || isPrimaryIndex(index)) {
            primaryInvoker.setShort(index, instance, value);
            return;
        }
        fieldInvokers[index].setShort(localIndexes[index], instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        if (directPrimary || isPrimaryIndex(index)) {
            primaryInvoker.setInt(index, instance, value);
            return;
        }
        fieldInvokers[index].setInt(localIndexes[index], instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        if (directPrimary || isPrimaryIndex(index)) {
            primaryInvoker.setLong(index, instance, value);
            return;
        }
        fieldInvokers[index].setLong(localIndexes[index], instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        if (directPrimary || isPrimaryIndex(index)) {
            primaryInvoker.setFloat(index, instance, value);
            return;
        }
        fieldInvokers[index].setFloat(localIndexes[index], instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        if (directPrimary || isPrimaryIndex(index)) {
            primaryInvoker.setDouble(index, instance, value);
            return;
        }
        fieldInvokers[index].setDouble(localIndexes[index], instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        if (directPrimary || isPrimaryIndex(index)) {
            primaryInvoker.setBoolean(index, instance, value);
            return;
        }
        fieldInvokers[index].setBoolean(localIndexes[index], instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        if (directPrimary || isPrimaryIndex(index)) {
            primaryInvoker.setChar(index, instance, value);
            return;
        }
        fieldInvokers[index].setChar(localIndexes[index], instance, value);
    }
}