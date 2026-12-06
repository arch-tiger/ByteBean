package com.github.archtiger.bytebean.core.support.model;

import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.function.Function;

/**
 * 基于 {@link ClassValue} 的按类强引用缓存，值由 {@link Function} 计算。
 * <p>
 * 每个 {@link Class} 成功计算一次后即绑定缓存值，后续 {@link #get(Class)} 直接返回；
 * 缓存随 Class 生命周期存在，Class 被卸载时对应值自动回收。
 * <p>
 * 注意：缓存值为强引用，只要 Class 不被卸载，值就不会被 GC，适合生成开销大、对象较小的场景。
 * 若值可能很大或需要在内存紧张时回收，参见 {@code ReflectUtil} 使用的 Caffeine 弱值缓存。
 * <p>
 * 计算函数必须是无副作用的纯函数，且不得返回 null。
 *
 * @param <T> 缓存值类型
 * @author ZIJIDELU
 */
public final class SimpleClassValue<T> extends ClassValue<T> {

    /**
     * 计算缓存值的函数；必须是无副作用的纯函数，且不得返回 null。
     */
    private final Function<Class<?>, T> function;

    /**
     * 创建按类缓存。
     *
     * @param function 根据目标 Class 计算缓存值的函数；必须是无副作用的纯函数，且不得返回 null
     * @throws NullPointerException function 为 null 时抛出
     */
    public SimpleClassValue(Function<Class<?>, T> function) {
        this.function = Objects.requireNonNull(function, "function");
    }

    @Override
    protected T computeValue(@NonNull Class<?> type) {
        return Objects.requireNonNull(function.apply(type), "function returned null");
    }
}
