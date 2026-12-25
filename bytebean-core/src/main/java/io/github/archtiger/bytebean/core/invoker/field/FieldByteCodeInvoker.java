package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.internal.bytecode.field.FieldByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;
import java.util.Optional;

/**
 * 字节码字段访问器的创建入口，本身不是访问器。
 * <p>
 * 生成类实例按目标 Class 缓存，弱键弱值，目标 Class 卸载时自动清除；失败结果一并缓存，
 * 缓存有效期内同一 Class 复用实例。访问模式（NESTMATE vs public）由 {@link AccessCapability}
 * 一次性探测并固化，每个类自始至终只走一种模式，无需调用方区分。
 * 合法性由生成方法分派校验保证（N>1 由 tableswitch default，
 * N=1 由直接路径索引比较），越界、写 final 与特化类型不符均抛 {@code Invalid field index}。
 * 生成失败时 {@link #of(Class)} 返回空 Optional，上层按 Optional 语义决定回退策略。
 */
public final class FieldByteCodeInvoker {

    /**
     * 生成类实例缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收；失败以空 Optional 缓存。
     */
    private static final Cache<Class<?>, Optional<FieldInvoker>> CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private FieldByteCodeInvoker() {
    }

    /**
     * 返回目标类对应的字节码字段访问器，命中缓存时复用同一实例。
     * 访问模式由 {@link AccessCapability#levelOf(Class)} 判定：PRIVATE 走 NESTMATE 生成，
     * PUBLIC_ONLY 走只访问 public 字段的生成。
     *
     * @param targetClass 目标类
     * @return 生成类实例；生成失败时为空 {@link Optional}
     * @throws NullPointerException targetClass 为 null
     */
    public static Optional<FieldInvoker> of(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return CACHE.get(targetClass, FieldByteCodeInvoker::create);
    }

    /**
     * 生成并实例化目标类的字段访问器；访问模式由目标类的 {@link AccessCapability.Level} 决定。
     *
     * @param targetClass 目标类
     * @return 生成类实例；生成失败时为空 `Optional`
     */
    private static Optional<FieldInvoker> create(Class<?> targetClass) {
        final boolean publicOnly =
                AccessCapability.levelOf(targetClass) == AccessCapability.Level.PUBLIC_ONLY;
        return (publicOnly
                ? FieldByteCodeInvokerGenerator.generatePublicClass(targetClass)
                : FieldByteCodeInvokerGenerator.generateClass(targetClass))
                .map(FieldByteCodeInvoker::instantiate);
    }

    private static FieldInvoker instantiate(Class<? extends FieldInvoker> invokerClass) {
        try {
            return invokerClass.getDeclaredConstructor().newInstance();
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }
}
