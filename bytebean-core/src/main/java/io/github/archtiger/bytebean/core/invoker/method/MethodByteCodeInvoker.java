package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.internal.bytecode.method.MethodByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.Optional;

/**
 * 字节码方法访问器的创建入口，本身不是访问器。
 * <p>
 * 生成类实例按目标 Class 缓存，弱键弱值，目标 Class 卸载时自动清除；失败结果一并缓存，
 * 缓存有效期内同一 Class 复用实例。两种模式各持一份缓存：{@link #of(Class)} 为 NESTMATE 模式，
 * {@link #ofPublic(Class)} 为只调用 public 可访问方法的 public 模式。
 * 本类不设委托层，所有入口直接把声明类局部索引交给生成类，
 * 合法性由生成方法分派校验决定（N>1 由 tableswitch default，N=1 由直接路径索引比较），
 * 异常消息由生成类以原局部索引构造。
 * 同返回类型方法在 MethodGroup 排序下按参数桶形成连续段，返回类型特化入口以多段 tableswitch 直接分派。
 * 生成类 checkcast / unbox 抛出的 ClassCastException 原样透出，不在本层转换。
 * 生成失败时 {@link #of(Class)} 返回 null，上层回退 MethodHandle 路径。
 */
public final class MethodByteCodeInvoker {

    /**
     * 生成类实例缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收；失败以空 Optional 缓存。
     */
    private static final Cache<Class<?>, Optional<RawMethodInvoker>> INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * public 模式实例缓存，与 NESTMATE 模式分开缓存，避免同一 Class 的两种模式互相顶替。
     */
    private static final Cache<Class<?>, Optional<RawMethodInvoker>> PUBLIC_INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private MethodByteCodeInvoker() {
    }

    /**
     * 返回目标声明类对应的字节码方法访问器，命中缓存时复用同一实例。
     *
     * @param targetClass 声明类，仅处理其自身声明的方法
     * @return 生成类实例；生成失败时为 null
     */
    @Nullable
    public static RawMethodInvoker of(Class<?> targetClass) {
        return INVOKER_CACHE.get(targetClass, MethodByteCodeInvoker::create).orElse(null);
    }

    /**
     * 返回目标声明类 public 模式的字节码方法访问器，只调用 public 可访问方法。
     *
     * @param targetClass 声明类
     * @return 生成类实例；无可调用方法或生成失败时为 null
     */
    @Nullable
    public static RawMethodInvoker ofPublic(Class<?> targetClass) {
        return PUBLIC_INVOKER_CACHE.get(targetClass, MethodByteCodeInvoker::createPublic).orElse(null);
    }

    /**
     * 生成并实例化目标类的方法访问器。
     *
     * @param targetClass 声明类
     * @return 生成类实例；生成失败时为空 `Optional`
     */
    private static Optional<RawMethodInvoker> create(Class<?> targetClass) {
        return instantiate(MethodByteCodeInvokerGenerator.generateClass(targetClass));
    }

    /**
     * 生成并实例化目标类 public 模式的方法访问器。
     *
     * @param targetClass 声明类
     * @return 生成类实例；生成失败时为空 `Optional`
     */
    private static Optional<RawMethodInvoker> createPublic(Class<?> targetClass) {
        return instantiate(MethodByteCodeInvokerGenerator.generatePublicClass(targetClass));
    }

    private static Optional<RawMethodInvoker> instantiate(
            Optional<Class<? extends RawMethodInvoker>> generateResult) {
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
