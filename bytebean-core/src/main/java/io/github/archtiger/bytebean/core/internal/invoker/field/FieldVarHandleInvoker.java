package io.github.archtiger.bytebean.core.internal.invoker.field;

import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;

/**
 * 基于 VarHandle 的字段访问器。
 * 当字段数量过多导致字节码生成不可行，或目标类无私有访问权时，作为回退策略使用。
 * 私有视图使用 privateLookupIn 支持私有字段访问，公开视图使用 publicLookup 只访问 public 字段。
 */
@Internal
public final class FieldVarHandleInvoker implements RawFieldInvoker {

    /**
     * 私有视图缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收。
     */
    private static final Cache<Class<?>, FieldVarHandleInvoker> PRIVATE_INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 公开视图缓存，与私有视图分开缓存，避免同一 Class 的两种视图互相顶替。
     */
    private static final Cache<Class<?>, FieldVarHandleInvoker> PUBLIC_INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private final VarHandle[] varHandles;

    /**
     * 可写字段数 W，写入合法区间为 [0, W)，与字节码 setter 的可写段同源
     */
    private final int writableCount;

    private final Class<?>[] fieldTypes;

    /**
     * 目标类，用于校验非法索引前先做实例强转，与字节码 checkCast 顺序一致
     */
    private final Class<?> targetClass;

    private FieldVarHandleInvoker(Class<?> targetClass, VarHandle[] varHandles, int writableCount, Class<?>[] fieldTypes) {
        this.targetClass = targetClass;
        this.varHandles = varHandles;
        this.writableCount = writableCount;
        this.fieldTypes = fieldTypes;
    }

    /**
     * 返回目标类的私有视图字段访问器，缓存有效期内同一 Class 复用同一实例。
     *
     * @param targetClass 目标类
     * @return FieldVarHandleInvoker 实例
     */
    public static FieldVarHandleInvoker of(Class<?> targetClass) {
        return PRIVATE_INVOKER_CACHE.get(targetClass, type -> create(type, false));
    }

    /**
     * 返回目标类的私有视图字段访问器；构建失败时返回 null，供上层按失败处理。
     *
     * @param targetClass 目标类
     * @return FieldVarHandleInvoker 实例；构建失败为 null
     */
    @Nullable
    public static FieldVarHandleInvoker tryOf(Class<?> targetClass) {
        return tryOf(targetClass, false);
    }

    /**
     * 返回目标类字段访问器；构建失败时返回 null，供上层按失败处理。
     *
     * @param targetClass 目标类
     * @param publicOnly  为 true 时使用 publicLookup 只取 public 字段
     * @return FieldVarHandleInvoker 实例；构建失败为 null
     */
    @Nullable
    public static FieldVarHandleInvoker tryOf(Class<?> targetClass, boolean publicOnly) {
        final Cache<Class<?>, FieldVarHandleInvoker> cache =
                publicOnly ? PUBLIC_INVOKER_CACHE : PRIVATE_INVOKER_CACHE;
        try {
            return cache.get(targetClass, type -> create(type, publicOnly));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * 解析字段并构建访问器实例。
     *
     * @param targetClass 目标类
     * @param publicOnly  为 true 时使用 publicLookup 且只保留 public 字段
     * @return FieldVarHandleInvoker 实例
     */
    private static FieldVarHandleInvoker create(Class<?> targetClass, boolean publicOnly) {
        final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(targetClass)
                .stream()
                .filter(e -> e.field().getDeclaringClass() == targetClass)
                .filter(e -> !publicOnly || AccessCapability.isUsable(e.field()))
                .toList();

        final VarHandle[] varHandles = new VarHandle[fields.size()];
        final Class<?>[] fieldTypes = new Class<?>[fields.size()];
        int writableCount = 0;

        try {
            final MethodHandles.Lookup lookup = publicOnly
                    ? MethodHandles.publicLookup()
                    : MethodHandles.privateLookupIn(targetClass, LOOKUP);
            for (int i = 0; i < varHandles.length; i++) {
                final FieldAccessMeta access = fields.get(i);
                varHandles[i] = lookup.unreflectVarHandle(access.field());
                fieldTypes[i] = access.field().getType();
                if (access.writable()) {
                    writableCount++;
                }
            }
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
        return new FieldVarHandleInvoker(targetClass, varHandles, writableCount, fieldTypes);
    }

    /**
     * 非法访问的统一出口：先做实例强转，再抛无效索引异常。
     * 实例类型不符时强转抛 ClassCastException，与字节码生成方法 checkCast 先于分派的顺序一致；
     * 实例类型相符才抛 Invalid field index。只在错误分支执行，正常路径零开销。
     */
    private void reject(Object instance, int index) {
        targetClass.cast(instance);
        throw new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
    }

    private void checkIndex(int index, Object instance) {
        if (index < 0 || index >= varHandles.length) {
            reject(instance, index);
        }
    }

    // 写入合法区间为 [0, W)；无 tableswitch 兜底，越界与写 final 在此拦截并统一报 Invalid field index
    private void checkWritable(int index, Object instance) {
        if (index < 0 || index >= writableCount) {
            reject(instance, index);
        }
    }

    private void checkType(int index, Class<?> expected, Object instance) {
        if (fieldTypes[index] != expected) {
            reject(instance, index);
        }
    }

    @Override
    public Object get(int index, Object instance) {
        checkIndex(index, instance);
        return varHandles[index].get(instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        checkWritable(index, instance);
        varHandles[index].set(instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        checkIndex(index, instance);
        checkType(index, byte.class, instance);
        return (byte) varHandles[index].get(instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        checkIndex(index, instance);
        checkType(index, short.class, instance);
        return (short) varHandles[index].get(instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        checkIndex(index, instance);
        checkType(index, int.class, instance);
        return (int) varHandles[index].get(instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        checkIndex(index, instance);
        checkType(index, long.class, instance);
        return (long) varHandles[index].get(instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        checkIndex(index, instance);
        checkType(index, float.class, instance);
        return (float) varHandles[index].get(instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        checkIndex(index, instance);
        checkType(index, double.class, instance);
        return (double) varHandles[index].get(instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        checkIndex(index, instance);
        checkType(index, boolean.class, instance);
        return (boolean) varHandles[index].get(instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        checkIndex(index, instance);
        checkType(index, char.class, instance);
        return (char) varHandles[index].get(instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        checkWritable(index, instance);
        checkType(index, byte.class, instance);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        checkWritable(index, instance);
        checkType(index, short.class, instance);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        checkWritable(index, instance);
        checkType(index, int.class, instance);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        checkWritable(index, instance);
        checkType(index, long.class, instance);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        checkWritable(index, instance);
        checkType(index, float.class, instance);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        checkWritable(index, instance);
        checkType(index, double.class, instance);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        checkWritable(index, instance);
        checkType(index, boolean.class, instance);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        checkWritable(index, instance);
        checkType(index, char.class, instance);
        varHandles[index].set(instance, value);
    }
}
