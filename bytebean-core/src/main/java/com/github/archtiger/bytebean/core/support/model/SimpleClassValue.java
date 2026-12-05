package com.github.archtiger.bytebean.core.support.model;

import java.util.function.Function;

/**
 * 基于 {@link ClassValue} 的按类缓存，值由 {@link Function} 计算。
 * <p>
 * 每个 {@link Class} 成功计算一次后即绑定缓存值，后续 {@link #get(Class)} 直接返回；
 * 缓存随 Class 生命周期存在，Class 被卸载时对应值自动回收。
 *
 * @param <T> 缓存值类型
 * @author ZIJIDELU
 */
public final class SimpleClassValue<T> extends ClassValue<T> {

    /** 计算缓存值的函数。 */
    private final Function<Class<?>, T> function;

    /**
     * 创建按类缓存。
     *
     * @param function 根据目标 Class 计算缓存值的函数
     */
    public SimpleClassValue(Function<Class<?>, T> function) {
        this.function = function;
    }

    @Override
    protected T computeValue(Class<?> type) {
        return function.apply(type);
    }
}
