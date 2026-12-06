package com.github.archtiger.bytebean.core.support.model;

import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.function.Function;

/**
 * 按 {@link Class} 索引的弱值缓存。
 * <p>
 * 值由 {@link Function} 计算后包成弱引用存入 {@link ClassValue}：目标 Class 卸载时条目随 Class 一并回收；
 * 值被 GC 清空后，下次 {@link #get(Class)} 重新计算并安装。
 * <p>
 * 同一轮安装中并发线程取得同一个值；值被 GC 后，后续访问会在新一轮计算中取得新值。因此计算函数必须
 * 无副作用，且不得返回 null。
 * <p>
 * 计算函数由本类长期持有，lambda 捕获的任何对象都会被一并钉住；因此不得捕获目标 Class 或缓存值，
 * 应使用不捕获外部状态的静态方法引用。
 *
 * @param <T> 缓存值类型
 */
public final class WeakClassValue<T> {

    /** 实际存储：条目随 Class 卸载清理，内部只持有值的弱引用壳。 */
    private final ClassValue<WeakReference<T>> values;

    /** 缓存未命中或弱引用被清空时调用的计算函数。 */
    private final Function<Class<?>, T> loader;

    /**
     * 创建弱值缓存。
     *
     * @param loader 根据目标 Class 计算缓存值的函数；必须是无副作用的纯函数，且不得返回 null
     * @throws NullPointerException loader 为 null 时抛出
     */
    public WeakClassValue(Function<Class<?>, T> loader) {
        this.loader = Objects.requireNonNull(loader, "loader");
        // 用匿名 ClassValue 承载弱引用壳，避免 WeakReference 出现在公开 API 签名中
        this.values = new ClassValue<>() {
            @Override
            protected WeakReference<T> computeValue(Class<?> type) {
                // null 与“弱引用被 GC 清空”无法区分，安装前直接拦截
                T value = Objects.requireNonNull(WeakClassValue.this.loader.apply(type), "loader returned null");
                return new WeakReference<>(value);
            }
        };
    }

    /**
     * 返回目标 Class 对应的缓存值；弱引用已被 GC 清空时重新计算。
     *
     * @param type 目标 Class，不能为 null
     * @return 当前缓存值，非 null
     * @throws NullPointerException type 为 null，或计算函数返回 null 时抛出
     */
    public T get(Class<?> type) {
        Objects.requireNonNull(type, "type");
        // 弱引用可能在任意 GC 后清空，循环处理“取到空引用 → 移除旧壳 → 重算”的竞态
        for (;;) {
            WeakReference<T> ref = values.get(type);
            T value = ref.get();
            // 值仍存活，直接返回
            if (value != null) {
                return value;
            }
            // 只移除失效的壳；若其他线程刚安装了同样已失效的引用，本次移除会一并清掉并重算
            values.remove(type);
        }
    }
}
