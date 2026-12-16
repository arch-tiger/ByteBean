package io.github.archtiger.bytebean.extensions.copier.internal.cache;

import io.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.util.Objects;
import java.util.function.Function;

/**
 * 复制计划的单层弱引用缓存：弱键弱值，缓存只弱引用键与值，不构成指向来源 / 目标 Class
 * 的强引用路径；条目随 GC 回收，回收后按需重建。
 * <p>
 * 键为 {@link CopyKey}。Caffeine 的 {@code weakKeys()} 按引用相等比较，调用方每次新建键时
 * 不会命中既有条目，只有同一键实例的重复读取才复用同一计划；这是为不持有类型对强引用
 * 而接受的语义，计划重建不改变复制结果。
 * <p>
 * 构建在 Caffeine 的按 key 原子区间内执行，同一键实例的并发首次调用只构建一次；
 * 构建抛异常时不写入缓存，下次调用重新构建。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @param <V> 计划类型
 * @author ZIJIDELU
 */
public final class PlanCache<V> {

    private final Cache<CopyKey, V> cache;
    private final Function<CopyKey, V> loader;

    /**
     * @param loader 未命中时的构建函数，必须非 null
     * @throws NullPointerException loader 为 null 时抛出
     */
    public PlanCache(Function<CopyKey, V> loader) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.cache = Caffeine.newBuilder()
                .weakKeys()
                .weakValues()
                .build();
    }

    /**
     * 取缓存计划；同一键实例命中时直接返回，未命中时构建。
     *
     * @param key 复制键，不能为 null
     * @return 复制计划
     */
    public V get(CopyKey key) {
        return cache.get(key, loader);
    }

    /**
     * 执行弱引用维护，供生命周期用例显式驱动；日常读写也会按需触发维护。
     */
    public void cleanUp() {
        cache.cleanUp();
    }
}
