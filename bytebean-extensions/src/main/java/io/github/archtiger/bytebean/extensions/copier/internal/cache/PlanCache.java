package io.github.archtiger.bytebean.extensions.copier.internal.cache;

import io.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.util.Objects;
import java.util.function.Function;

/**
 * 复制计划的两层缓存：L1 有界强引用保证热类型对稳定命中，L2 弱值允许计划被回收后重建。
 * <p>
 * 键为 {@link CopyKey}（值相等），因此 L1 的强键可正常命中；L2 保持 {@code weakValues()}，value 被 GC
 * 回收后条目移除，键对 Class 的强引用随之释放，不会永久钉住类型对。
 * <p>
 * 读取顺序 L1 → L2 → 构建；构建后先写 L2 再写 L1。{@code l1.get} 对相等键原子执行，
 * 同一类型对的并发首次调用只构建一次。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @param <V> 计划类型
 * @author ZIJIDELU
 */
public final class PlanCache<V> {

    /** L1 容量上限：每个计划缓存最多 512 条，两个缓存合计最多 1024 份计划。 */
    public static final int L1_MAXIMUM_SIZE = 512;

    private final Cache<CopyKey, V> l1;
    private final Cache<CopyKey, V> l2;
    private final Function<CopyKey, V> loader;

    /**
     * @param loader 未命中时的构建函数，必须非 null
     * @throws NullPointerException loader 为 null 时抛出
     */
    public PlanCache(Function<CopyKey, V> loader) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.l1 = Caffeine.newBuilder()
                .maximumSize(L1_MAXIMUM_SIZE)
                .build();
        this.l2 = Caffeine.newBuilder()
                .weakValues()
                .build();
    }

    /**
     * 取缓存计划；L1 未命中时先查 L2，仍未命中才构建。
     *
     * @param key 复制键，不能为 null
     * @return 复制计划
     */
    public V get(CopyKey key) {
        return l1.get(key, k -> {
            final V cached = l2.getIfPresent(k);
            if (cached != null) {
                return cached;
            }
            final V value = loader.apply(k);
            if (value != null) {
                l2.put(k, value);
            }
            return value;
        });
    }

    /**
     * 执行两层维护：清理 L1 的淘汰队列与 L2 中弱值已被回收的条目，使键对 Class 的引用及时释放。
     * <p>
     * 日常读写也会触发维护；本方法供卸载与重建用例显式驱动，不参与热路径。
     */
    public void cleanUp() {
        l1.cleanUp();
        l2.cleanUp();
    }

    /**
     * L1 当前条目数（先执行维护再取估算值），供容量与淘汰用例使用。
     *
     * @return L1 条目数估算
     */
    public long l1Size() {
        cleanUp();
        return l1.estimatedSize();
    }

    /**
     * L1 是否仍持有该键，供容量与淘汰用例诊断使用。
     *
     * @param key 复制键
     * @return L1 命中返回 true
     */
    public boolean l1Contains(CopyKey key) {
        return l1.getIfPresent(key) != null;
    }
}
