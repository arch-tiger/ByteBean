package com.github.archtiger.bytebean.core.support.model;

import java.util.function.Function;

/**
 * 基于 {@link ClassValue} 的按类缓存，值由 {@link Function} 计算。
 * <p>
 * 每个 {@link Class} 成功计算一次后即绑定缓存值，后续 {@link #get(Class)} 直接返回；
 * 计算过程由 {@link ClassValue} 保证线程安全。缓存随 Class 生命周期存在，
 * Class 被卸载时对应值自动回收，不会像静态 Map 那样阻止类加载器回收。
 * <p>
 * 如果 {@link #computeValue(Class)} 抛出异常，则不会缓存结果，后续访问会重新计算。
 *
 * @param <T> 缓存值类型
 * @author ZIJIDELU
 * @since 1.0.0
 */
public final class SimpleClassValue<T> extends ClassValue<T> {

    /**
     * 用于计算缓存值的函数。
     */
    private final Function<Class<?>, T> function;

    /**
     * 创建按类缓存。
     *
     * @param function 根据目标 Class 计算缓存值的函数
     */
    public SimpleClassValue(Function<Class<?>, T> function) {
        this.function = function;
    }

    /**
     * 计算目标 Class 对应的缓存值，由 {@link ClassValue#get(Class)} 调用。
     *
     * @param type 目标 Class
     * @return 缓存值
     */
    @Override
    protected T computeValue(Class<?> type) {
        return function.apply(type);
    }
}
