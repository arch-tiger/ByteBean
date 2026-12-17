package io.github.archtiger.bytebean.core.internal.invoker.field;

import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.bytecode.field.FieldByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import io.github.archtiger.bytebean.core.Holder;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;

/**
 * 字节码字段访问器的创建入口，本身不是访问器。
 * <p>
 * 生成类实例按目标 Class 缓存，弱键弱值，目标 Class 卸载时自动清除；失败结果一并缓存，
 * 缓存有效期内同一 Class 复用实例。合法性由生成方法分派校验保证（N>1 由 tableswitch default，
 * N=1 由直接路径索引比较），越界、写 final 与特化类型不符均抛 {@code Invalid field index}。
 * 生成失败时 {@link #of(Class)} 返回 null，上层回退 VarHandle 路径。
 */
@Internal
public final class FieldByteCodeInvoker {

    /**
     * 生成类实例缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收；失败以空 Holder 缓存。
     */
    private static final Cache<Class<?>, Holder<RawFieldInvoker>> INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private FieldByteCodeInvoker() {
    }

    /**
     * 返回目标类对应的字节码字段访问器，命中缓存时复用同一实例。
     *
     * @param targetClass 目标类
     * @return 生成类实例；生成失败时为 null
     */
    @Nullable
    public static RawFieldInvoker of(Class<?> targetClass) {
        return INVOKER_CACHE.get(targetClass, FieldByteCodeInvoker::create).value();
    }

    /**
     * 生成并实例化目标类的字段访问器。
     *
     * @param targetClass 目标类
     * @return 生成类实例的 Holder；生成失败时为空 Holder
     */
    private static Holder<RawFieldInvoker> create(Class<?> targetClass) {
        final ByteCodeGenerateResult<Class<? extends RawFieldInvoker>> generateResult =
                FieldByteCodeInvokerGenerator.generateClass(targetClass);
        if (!generateResult.ok()) {
            return Holder.empty();
        }
        final Class<? extends RawFieldInvoker> invokerClass = Objects.requireNonNull(generateResult.invokerClass());
        try {
            return Holder.of(invokerClass.getDeclaredConstructor().newInstance());
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }
}
