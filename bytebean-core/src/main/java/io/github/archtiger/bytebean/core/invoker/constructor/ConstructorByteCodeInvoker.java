package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.internal.bytecode.constructor.ConstructorByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;
import java.util.Optional;

/**
 * 字节码构造器访问器的创建入口，本身不是访问器。
 * <p>
 * 生成类实例按目标 Class 缓存，弱键弱值，目标 Class 卸载时自动清除；失败结果一并缓存，
 * 缓存有效期内同一 Class 复用实例。访问模式（NESTMATE vs public）由 {@link io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability}
 * 一次性探测并固化，每个类自始至终只走一种模式，无需调用方区分。
 * 生成失败时 {@link #of(Class)} 返回空 Optional，上层按 Optional 语义决定回退策略。
 * <p>
 * 索引边界由生成类 tableswitch default 兜底；实参个数不匹配时由 AALOAD / invoke 自然抛
 * ArrayIndexOutOfBoundsException / NPE，不做显式校验——与方法域及 MethodHandle 回退路径行为对齐。
 */
public final class ConstructorByteCodeInvoker {

    /**
     * 生成类实例缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收；失败以空 Optional 缓存。
     */
    private static final Cache<Class<?>, Optional<ConstructorInvoker>> CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private ConstructorByteCodeInvoker() {
    }

    /**
     * 返回目标类的构造器访问器，缓存有效期内同一 Class 复用同一实例。
     * 访问模式由 {@link io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability#levelOf(Class)} 判定：
     * PRIVATE 走 NESTMATE 生成，PUBLIC_ONLY 走只调用 public 构造器的生成。
     *
     * @param targetClass 声明类
     * @return 生成类实例；生成失败时为空 {@link Optional}
     * @throws NullPointerException targetClass 为 null
     */
    public static Optional<ConstructorInvoker> of(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return CACHE.get(targetClass, ConstructorByteCodeInvoker::create);
    }

    /**
     * 生成并实例化目标类的构造器访问器；访问模式由目标类的 AccessCapability.Level 决定。
     *
     * @param targetClass 声明类
     * @return 生成类实例；生成失败时为空 `Optional`
     */
    private static Optional<ConstructorInvoker> create(Class<?> targetClass) {
        final boolean publicOnly =
                io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability.levelOf(targetClass)
                        == io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability.Level.PUBLIC_ONLY;
        return (publicOnly
                ? ConstructorByteCodeInvokerGenerator.generatePublicClass(targetClass)
                : ConstructorByteCodeInvokerGenerator.generateClass(targetClass))
                .map(ConstructorByteCodeInvoker::instantiate);
    }

    private static ConstructorInvoker instantiate(Class<? extends ConstructorInvoker> invokerClass) {
        try {
            return invokerClass.getDeclaredConstructor().newInstance();
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }
}
