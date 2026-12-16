package io.github.archtiger.bytebean.core.support.utils;

import io.github.archtiger.bytebean.core.support.Internal;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.util.Objects;
import java.util.function.Function;

/**
 * 按目标 Class 索引的两层缓存，用于持有 Field / Method / 访问器实例等重对象。
 * <p>
 * 生成结果不用本类：生成类只由目标 Class 引用，改用 {@link ClassValue} 随 Class 卸载回收。
 * <p>
 * L1 为有界强引用缓存（强 key + 强 value），命中即返回同一实例，避免弱值被回收后反复重建；
 * 容量上限 {@link #L1_MAXIMUM_SIZE} 同时是这类重对象的常驻内存上限，超出后按 Caffeine 策略淘汰。
 * L2 为弱键弱值缓存，条目随目标 Class 卸载或内存压力自动回收，作为 L1 未命中时的回退。
 * <p>
 * 读取顺序：L1 → L2 → 加载函数。加载成功后先写 L2 再写 L1；L1 淘汰或 L2 被回收后，
 * 下一次访问按同一加载函数重建，语义与索引不变。
 * <p>
 * 加载函数在 L1 的按 key 原子区间内执行，同一 Class 的并发首次访问只构建一次。
 * 加载函数返回 null 表示构建失败，此时不写入任何一层，下次访问重新尝试。
 * <p>
 * 仅适用于 {@link Class} 作为 key；带视图或组合键的缓存必须拆成按 Class 的独立实例，
 * 否则弱键（同一性比较）永不命中。
 *
 * @param <V> 缓存值类型
 * @author archtiger
 */
@Internal
public final class ClassCache<V> {

    /**
     * L1 强引用容量上限，默认 512；调大即提高常驻内存与 Class 驻留窗口。
     */
    public static final int L1_MAXIMUM_SIZE = 512;

    private final Cache<Class<?>, V> l1;
    private final Cache<Class<?>, V> l2;
    private final Function<Class<?>, V> loader;

    /**
     * @param loader 未命中时的构建函数；返回 null 表示构建失败，不写缓存
     * @throws NullPointerException loader 为 null 时抛出
     */
    public ClassCache(Function<Class<?>, V> loader) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.l1 = Caffeine.newBuilder()
                .maximumSize(L1_MAXIMUM_SIZE)
                .build();
        this.l2 = Caffeine.newBuilder()
                .weakKeys()
                .weakValues()
                .build();
    }

    /**
     * 返回目标类的缓存值，未命中时按加载函数构建。
     *
     * @param type 目标类，不能为 null
     * @return 缓存值；加载函数返回 null 时为 null
     */
    public V get(Class<?> type) {
        return l1.get(type, key -> {
            final V cached = l2.getIfPresent(key);
            if (cached != null) {
                return cached;
            }
            final V value = loader.apply(key);
            if (value != null) {
                l2.put(key, value);
            }
            return value;
        });
    }

    /**
     * L1 当前条目数（先执行维护再取估算值），用于验证容量上限与淘汰行为。
     *
     * @return L1 条目数估算
     */
    public long l1Size() {
        l1.cleanUp();
        return l1.estimatedSize();
    }
}
