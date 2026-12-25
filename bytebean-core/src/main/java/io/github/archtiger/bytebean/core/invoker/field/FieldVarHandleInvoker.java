package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 基于 VarHandle 的字段访问器。
 * 当字节码生成不可行时，作为回退策略使用。访问模式（privateLookupIn vs publicLookup）
 * 由 {@link AccessCapability} 一次性探测并固化，每个类自始至终只走一种模式。
 */
public final class FieldVarHandleInvoker implements FieldInvoker {

    /**
     * 缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收；失败以空 Optional 缓存。
     */
    private static final Cache<Class<?>, Optional<FieldVarHandleInvoker>> CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private final VarHandle[] varHandles;

    private FieldVarHandleInvoker(VarHandle[] varHandles) {
        this.varHandles = varHandles;
    }

    /**
     * 返回目标类字段访问器，缓存有效期内同一 Class 复用同一实例。
     * 访问模式由 {@link AccessCapability#levelOf(Class)} 判定：PRIVATE 走 privateLookupIn，
     * PUBLIC_ONLY 走 publicLookup 且只保留 public 字段。构建失败时返回空 Optional。
     *
     * @param targetClass 目标类
     * @return FieldVarHandleInvoker 实例；构建失败为空 {@link Optional}
     * @throws NullPointerException targetClass 为 null
     */
    public static Optional<FieldVarHandleInvoker> of(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return CACHE.get(targetClass, FieldVarHandleInvoker::create);
    }

    /**
     * 解析字段并构建访问器实例；访问模式由目标类的 {@link AccessCapability.Level} 决定。
     * 构建失败（如无字段可访问、反射失败）时返回空 Optional 并被缓存，避免重复尝试。
     *
     * @param targetClass 目标类
     * @return FieldVarHandleInvoker 实例；构建失败为空 {@link Optional}
     */
    private static Optional<FieldVarHandleInvoker> create(Class<?> targetClass) {
        final boolean publicOnly =
                AccessCapability.levelOf(targetClass) == AccessCapability.Level.PUBLIC_ONLY;
        final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(targetClass)
                .stream()
                .filter(e -> e.field().getDeclaringClass() == targetClass)
                .filter(e -> !publicOnly || AccessCapability.isUsable(e.field()))
                .toList();

        final VarHandle[] varHandles = new VarHandle[fields.size()];

        try {
            final MethodHandles.Lookup lookup = publicOnly
                    ? MethodHandles.publicLookup()
                    : MethodHandles.privateLookupIn(targetClass, LOOKUP);
            for (int i = 0; i < varHandles.length; i++) {
                final FieldAccessMeta access = fields.get(i);
                varHandles[i] = lookup.unreflectVarHandle(access.field());
            }
        } catch (IllegalAccessException e) {
            return Optional.empty();
        }
        return Optional.of(new FieldVarHandleInvoker(varHandles));
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= varHandles.length) {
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
        checkIndex(index);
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
        checkIndex(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        checkIndex(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        checkIndex(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        checkIndex(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        checkIndex(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        checkIndex(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        checkIndex(index);
        varHandles[index].set(instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        checkIndex(index);
        varHandles[index].set(instance, value);
    }
}
