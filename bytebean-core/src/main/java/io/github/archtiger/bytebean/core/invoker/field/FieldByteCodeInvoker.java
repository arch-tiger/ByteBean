package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.internal.bytecode.field.FieldByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.Optional;

/**
 * 字节码字段访问器的创建入口，本身不是访问器。
 * <p>
 * 生成类实例按目标 Class 缓存，弱键弱值，目标 Class 卸载时自动清除；失败结果一并缓存，
 * 缓存有效期内同一 Class 复用实例。两种模式各持一份缓存：{@link #of(Class)} 为 NESTMATE 模式，
 * {@link #ofPublic(Class)} 为只访问 public 字段的 public 模式。
 * 合法性由生成方法分派校验保证（N>1 由 tableswitch default，
 * N=1 由直接路径索引比较），越界、写 final 与特化类型不符均抛 {@code Invalid field index}。
 * 生成失败时 {@link #of(Class)} 返回 null，上层回退 VarHandle 路径。
 */
public final class FieldByteCodeInvoker {

    /**
     * 生成类实例缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收；失败以空 Optional 缓存。
     */
    private static final Cache<Class<?>, Optional<RawFieldInvoker>> INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * public 模式实例缓存，与 NESTMATE 模式分开缓存，避免同一 Class 的两种模式互相顶替。
     */
    private static final Cache<Class<?>, Optional<RawFieldInvoker>> PUBLIC_INVOKER_CACHE =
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
        return INVOKER_CACHE.get(targetClass, FieldByteCodeInvoker::create).orElse(null);
    }

    /**
     * 返回目标类 public 模式的字节码字段访问器，只访问 public 字段。
     *
     * @param targetClass 目标类
     * @return 生成类实例；无可访问字段或生成失败时为 null
     */
    @Nullable
    public static RawFieldInvoker ofPublic(Class<?> targetClass) {
        return PUBLIC_INVOKER_CACHE.get(targetClass, FieldByteCodeInvoker::createPublic).orElse(null);
    }

    /**
     * 生成并实例化目标类的字段访问器。
     *
     * @param targetClass 目标类
     * @return 生成类实例；生成失败时为空 `Optional`
     */
    private static Optional<RawFieldInvoker> create(Class<?> targetClass) {
        return instantiate(FieldByteCodeInvokerGenerator.generateClass(targetClass));
    }

    /**
     * 生成并实例化目标类 public 模式的字段访问器。
     *
     * @param targetClass 目标类
     * @return 生成类实例；生成失败时为空 `Optional`
     */
    private static Optional<RawFieldInvoker> createPublic(Class<?> targetClass) {
        return instantiate(FieldByteCodeInvokerGenerator.generatePublicClass(targetClass));
    }

    private static Optional<RawFieldInvoker> instantiate(
            Optional<Class<? extends RawFieldInvoker>> generateResult) {
        if (generateResult.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(generateResult.get().getDeclaredConstructor().newInstance());
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }
}
