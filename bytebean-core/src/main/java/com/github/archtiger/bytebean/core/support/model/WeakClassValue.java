package com.github.archtiger.bytebean.core.support.model;

import org.jspecify.annotations.NonNull;

import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.function.Function;

/**
 * 按 {@link Class} 索引的弱值缓存。
 * <p>
 * 值由 {@link Function} 计算后包成弱引用存入 {@link ClassValue}：目标 Class 卸载时条目随 Class 一并回收。
 * 值被 GC 清空后，该 Class 的缓存即视为失效，后续 {@link #get(Class)} 返回 {@code null}，不会自动重算。
 * <p>
 * 同一轮安装中并发线程取得同一个值；值被 GC 后不再产生新一轮。因此计算函数必须无副作用，且不得返回 null。
 * <p>
 * 计算函数由本类长期持有，lambda 捕获的任何对象都会被一并钉住；因此不得捕获目标 Class 或缓存值，
 * 应使用不捕获外部状态的静态方法引用。
 *
 * @param <T> 缓存值类型
 */
public final class WeakClassValue<T> {

    private final ClassValue<WeakReference<T>> values;

    public WeakClassValue(Function<Class<?>, T> loader) {
        Objects.requireNonNull(loader, "loader");
        this.values = new ClassValue<>() {
            @Override
            protected WeakReference<T> computeValue(@NonNull Class<?> type) {
                T value = Objects.requireNonNull(loader.apply(type), "loader returned null");
                return new WeakReference<>(value);
            }
        };
    }

    /**
     * 返回目标 Class 对应的缓存值；弱引用已被 GC 清空时返回 {@code null} 且不重算。
     *
     * @param type 目标 Class，不能为 null
     * @return 当前缓存值；若值已被 GC 清空则返回 {@code null}
     * @throws NullPointerException type 为 null 时抛出
     */
    public T get(Class<?> type) {
        WeakReference<T> weakReference = values.get(Objects.requireNonNull(type, "type"));
        return weakReference.get();
    }
}