package io.github.archtiger.bytebean.core.support.utils;

import io.github.archtiger.bytebean.core.support.Internal;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.util.Objects;
import java.util.function.Function;

/**
 * 按目标 Class 索引的弱引用缓存，用于持有 Field / Method / 访问器实例等重对象。
 * <p>
 * 生成结果不用本类：生成类只由目标 Class 引用，改用 {@link ClassValue} 随 Class 卸载回收。
 * <p>
 * 单层弱键弱值：键、值与目标 Class 之间均无强引用，无外部强引用时条目随 GC 回收，
 * 目标 Class 与其 ClassLoader 可卸载；回收后下一次访问按同一加载函数重建，
 * 索引、查询、调用与异常语义不变，不保证实例身份。
 * <p>
 * 加载函数在 Caffeine 的按 key 原子区间内执行，同一 Class 的并发首次访问只构建一次。
 * 加载函数返回 null 表示构建失败，此时不写入缓存，下次访问重新尝试。
 * <p>
 * 仅适用于 {@link Class} 作为 key；带视图或组合键的缓存必须拆成按 Class 的独立实例，
 * 否则弱键（同一性比较）永不命中。
 *
 * @param <V> 缓存值类型
 * @author archtiger
 */
@Internal
public final class ClassCache<V> {

    private final Cache<Class<?>, V> cache;
    private final Function<Class<?>, V> loader;

    /**
     * @param loader 未命中时的构建函数；返回 null 表示构建失败，不写缓存
     * @throws NullPointerException loader 为 null 时抛出
     */
    public ClassCache(Function<Class<?>, V> loader) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.cache = Caffeine.newBuilder()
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
        return cache.get(type, loader);
    }

    /**
     * 执行弱引用维护，供生命周期用例显式驱动；日常读写也会按需触发维护。
     */
    public void cleanUp() {
        cache.cleanUp();
    }
}
