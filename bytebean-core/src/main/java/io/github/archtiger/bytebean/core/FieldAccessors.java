package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Field;
import java.util.*;

/**
 * 字段访问器集合，聚合目标类及其父类的所有可访问字段，
 * 维护统一索引空间并委托给对应声明类的 {@link RawFieldInvoker} 执行读写。
 * <p>
 * 调用方传入继承链统一索引，基础 invoker 只接受声明类内局部索引；
 * 本类在转发前完成「统一索引 → 声明类 + 局部索引」的转换。
 * 统一索引按声明类位打包：每个声明类占一个定宽段 {@code index = (seg << shift) | localIndex}，
 * 段号按子类在前的顺序分配，当前类有字段时占 0 号段且使用专用 {@code primaryInvoker} 直接转发，
 * 跳过移位、掩码与数组访问；其余段以一次无符号右移取 invoker、一次按位与取局部索引，无需逐索引查路由数组。
 * <p>
 * 聚合层只保护自身路由数组访问：负数索引在 primary 分支拒绝，段号越界在异常路径翻译为统一异常；
 * 段内未分配槽位由基础 invoker 的分派校验兜底。
 * <p>
 * 不可变：全部字段为 final，可安全跨线程共享。
 * 使用按类的单层弱引用 Caffeine 缓存：条目随目标 Class 卸载回收，回收后按需重建。
 *
 * @author archtiger
 */
public final class FieldAccessors implements FieldInvoker {

    /**
     * 全局缓存，按目标类索引。弱键弱值，不阻止目标 Class 卸载。
     */
    private static final Cache<Class<?>, Optional<FieldAccessors>> FIELD_ACCESSORS_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 按声明类段号排列的基础访问器数组，同一声明类的字段共享同一个 invoker 实例。
     */
    private final RawFieldInvoker[] invokers;

    /**
     * 统一索引低位宽度，取所有声明类局部索引最大值的二进制位数；局部索引占 {@code 1 << shift} 个槽位。
     */
    private final int shift;

    /**
     * 统一索引低位掩码，等于 {@code (1 << shift) - 1}，用于取出声明类局部索引。
     */
    private final int mask;

    /**
     * 0 号段专用 invoker（当前类有字段时即当前类 invoker），用固定偏移的 getfield 替代数组下标访问。
     */
    private final RawFieldInvoker primaryInvoker;

    /**
     * 当前类段的统一索引上界，等于 {@code 1 << shift}（当前类无字段时为 0）。
     * 负数索引由聚合层拒绝，段内未分配槽位交给基础 invoker 的分派校验拒绝。
     */
    private final int primaryLimit;

    /**
     * 字段可写标记数组，按打包统一索引为下标；段内未分配槽位恒为 false。
     */
    private final boolean[] writable;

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
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     *
     * @param invokers     按声明类段号排列的基础访问器数组
     * @param shift        统一索引低位宽度
     * @param primaryCount 当前类声明的字段数，为 0 时关闭 0 号段快路径
     * @param writable     字段可写标记数组，按打包统一索引为下标
     * @param fieldIndexes 反射字段对象到统一索引的映射
     */
    private FieldAccessors(RawFieldInvoker[] invokers,
                           int shift,
                           int primaryCount,
                           boolean[] writable,
                           Map<Field, Integer> fieldIndexes) {
        this.invokers = invokers;
        this.shift = shift;
        this.mask = (1 << shift) - 1;
        this.primaryInvoker = invokers[0];
        this.primaryLimit = primaryCount > 0 ? (1 << shift) : 0;
        this.writable = writable;
        this.fieldIndexes = fieldIndexes;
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
     * @return FieldAccessors 实例；目标类无可访问字段时返回空 Optional（Optional.empty()）
     */
    public static Optional<FieldAccessors> of(Class<?> targetClass) {
        return FIELD_ACCESSORS_CACHE.get(targetClass, FieldAccessors::build);
    }

    private static Optional<FieldAccessors> build(Class<?> targetClass) {
        final List<FieldAccessMeta> resolvedFields = ByteBeanMemberResolver.resolveFields(targetClass);
        if (AccessCapability.levelOf(targetClass) == AccessCapability.Level.NONE) {
            return Optional.empty();
        }

        // 先按访问能力裁剪成员再分配统一索引，索引保持连续；PRIVATE 声明类的成员全部保留
        final List<FieldAccessMeta> resolved = resolvedFields.stream()
                .filter(meta -> AccessCapability.isUsable(meta.field()))
                .toList();
        if (resolved.isEmpty()) {
            return Optional.empty();
        }

        // 声明类建立不了基础 invoker 时跳过其成员，避免单个 JDK 声明类的失败拖垮整个访问器
        final Map<Class<?>, RawFieldInvoker> invokersByClass = new LinkedHashMap<>();
        final Map<Class<?>, Map<Field, Integer>> localIndexMaps = new LinkedHashMap<>();
        final List<FieldAccessMeta> fieldAccessMetaList = new ArrayList<>(resolved.size());
        int maxLocalCount = 0;
        for (FieldAccessMeta meta : resolved) {
            final Class<?> declaringClass = meta.field().getDeclaringClass();
            if (!invokersByClass.containsKey(declaringClass)) {
                invokersByClass.put(declaringClass, invokerFor(declaringClass));
            }
            if (invokersByClass.get(declaringClass) == null) {
                continue;
            }
            final Map<Field, Integer> localIndexMap =
                    localIndexMaps.computeIfAbsent(declaringClass, FieldAccessors::localIndexMapFor);
            if (!localIndexMap.containsKey(meta.field())) {
                continue;
            }
            maxLocalCount = Math.max(maxLocalCount, localIndexMap.size());
            fieldAccessMetaList.add(meta);
        }
        if (fieldAccessMetaList.isEmpty()) {
            return Optional.empty();
        }

        final int fieldCount = fieldAccessMetaList.size();

        // 段宽取所有声明类局部索引最大值的位数，保证 localIndex < (1 << shift)
        final int shift = 32 - Integer.numberOfLeadingZeros(maxLocalCount - 1);
        final int segmentSlots = 1 << shift;
        final List<RawFieldInvoker> invokerList = new ArrayList<>(invokersByClass.size());
        final Map<Class<?>, Integer> segmentByClass = new HashMap<>();
        final boolean[] writable = new boolean[invokersByClass.size() * segmentSlots];
        final Map<Field, Integer> fieldIndexes = new LinkedHashMap<>(fieldCount);

        // fieldAccessMetaList 按声明类层级升序，当前类有字段时先出现，占 0 号段且 invoker 存于 invokers[0]
        int primaryCount = 0;
        for (int i = 0; i < fieldCount; i++) {
            final FieldAccessMeta fieldAccessMeta = fieldAccessMetaList.get(i);
            final Field field = fieldAccessMeta.field();
            final Class<?> declaringClass = field.getDeclaringClass();

            final int seg = segmentByClass.computeIfAbsent(declaringClass, declaring -> {
                invokerList.add(invokersByClass.get(declaring));
                return invokerList.size() - 1;
            });
            final int localIndex = localIndexMaps.get(declaringClass).get(field);
            final int packedIndex = (seg << shift) | localIndex;
            writable[packedIndex] = fieldAccessMeta.writable();
            fieldIndexes.put(field, packedIndex);
            if (declaringClass == targetClass) {
                primaryCount++;
            }
        }

        return Optional.of(new FieldAccessors(invokerList.toArray(new RawFieldInvoker[0]),
                shift, primaryCount, writable, Collections.unmodifiableMap(fieldIndexes)));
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

    // 优先 ByteCode，生成失败回退 VarHandle：PRIVATE 声明类走 NESTMATE 模式，
    // PUBLIC_ONLY 声明类走 public 模式（只发射 public 字段），失败再回退 publicLookup 句柄。
    // 拿不到 public 句柄时返回 null，由 of() 跳过该声明类的成员，不让单个 JDK 声明类拖垮整体构建
    private static RawFieldInvoker invokerFor(Class<?> declaringClass) {
        if (AccessCapability.levelOf(declaringClass) == AccessCapability.Level.PUBLIC_ONLY) {
            final RawFieldInvoker publicByteCode = FieldByteCodeInvoker.ofPublic(declaringClass);
            return Objects.requireNonNullElseGet(publicByteCode,
                    () -> FieldVarHandleInvoker.tryOf(declaringClass, true));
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

    // primary 段快路径：仅当索引落在当前类段区间（含段内未分配槽位）时校验并转发；
    // 段外索引（seg > 0）直接交由 invokerAt 路由，不经过本方法的越界检查
    private boolean isPrimaryIndex(int index) {
        if (index >= primaryLimit) {
            return false;
        }
        // 负数索引恒 < primaryLimit，在此拒绝；段内未分配的槽位交给基础 invoker 拒绝
        if (index < 0) {
            throw invalidFieldIndex(index);
        }
        return true;
    }

    // 非 primary 段路由：段号越界由数组访问自身的边界检查拦截，在异常路径翻译为统一异常；
    // catch 只覆盖数组下标读取，不包住 invoke，避免误吞基础 invoker 对非法局部索引抛出的同类异常
    private RawFieldInvoker invokerAt(int index) {
        try {
            return invokers[index >>> shift];
        } catch (ArrayIndexOutOfBoundsException e) {
            throw invalidFieldIndex(index);
        }
    }

    // 异常构造走冷路径，保持热路径体积稳定可内联
    private static IllegalArgumentException invalidFieldIndex(int index) {
        return new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
    }

    @Override
    public Object get(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            return primaryInvoker.get(index, instance);
        }
        return invokerAt(index).get(index & mask, instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        if (isPrimaryIndex(index)) {
            primaryInvoker.set(index, instance, value);
            return;
        }
        invokerAt(index).set(index & mask, instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            return primaryInvoker.getByte(index, instance);
        }
        return invokerAt(index).getByte(index & mask, instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            return primaryInvoker.getShort(index, instance);
        }
        return invokerAt(index).getShort(index & mask, instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            return primaryInvoker.getInt(index, instance);
        }
        return invokerAt(index).getInt(index & mask, instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            return primaryInvoker.getLong(index, instance);
        }
        return invokerAt(index).getLong(index & mask, instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            return primaryInvoker.getFloat(index, instance);
        }
        return invokerAt(index).getFloat(index & mask, instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            return primaryInvoker.getDouble(index, instance);
        }
        return invokerAt(index).getDouble(index & mask, instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            return primaryInvoker.getBoolean(index, instance);
        }
        return invokerAt(index).getBoolean(index & mask, instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            return primaryInvoker.getChar(index, instance);
        }
        return invokerAt(index).getChar(index & mask, instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        if (isPrimaryIndex(index)) {
            primaryInvoker.setByte(index, instance, value);
            return;
        }
        invokerAt(index).setByte(index & mask, instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        if (isPrimaryIndex(index)) {
            primaryInvoker.setShort(index, instance, value);
            return;
        }
        invokerAt(index).setShort(index & mask, instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        if (isPrimaryIndex(index)) {
            primaryInvoker.setInt(index, instance, value);
            return;
        }
        invokerAt(index).setInt(index & mask, instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        if (isPrimaryIndex(index)) {
            primaryInvoker.setLong(index, instance, value);
            return;
        }
        invokerAt(index).setLong(index & mask, instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        if (isPrimaryIndex(index)) {
            primaryInvoker.setFloat(index, instance, value);
            return;
        }
        invokerAt(index).setFloat(index & mask, instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        if (isPrimaryIndex(index)) {
            primaryInvoker.setDouble(index, instance, value);
            return;
        }
        invokerAt(index).setDouble(index & mask, instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        if (isPrimaryIndex(index)) {
            primaryInvoker.setBoolean(index, instance, value);
            return;
        }
        invokerAt(index).setBoolean(index & mask, instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        if (isPrimaryIndex(index)) {
            primaryInvoker.setChar(index, instance, value);
            return;
        }
        invokerAt(index).setChar(index & mask, instance, value);
    }
}