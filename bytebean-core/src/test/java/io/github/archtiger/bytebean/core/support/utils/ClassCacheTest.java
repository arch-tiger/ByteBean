package io.github.archtiger.bytebean.core.support.utils;

import io.github.archtiger.bytebean.core.fixtures.loader.DetachedClassLoader;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeclarationOrderEntity;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ClassCache} 两层缓存行为测试。
 */
class ClassCacheTest {

    /**
     * CL-001：L1 强引用命中，GC 后仍返回同一实例，不触发重新加载。
     */
    @Test
    void l1KeepsIdentityAcrossGc() throws InterruptedException {
        AtomicInteger loads = new AtomicInteger();
        ClassCache<Object> cache = new ClassCache<>(type -> {
            loads.incrementAndGet();
            return new Object();
        });

        Object first = cache.get(String.class);
        for (int i = 0; i < 3; i++) {
            System.gc();
            Thread.sleep(20);
            assertSame(first, cache.get(String.class));
        }
        assertEquals(1, loads.get());
    }

    /**
     * CL-002：L1 条目数不超过 {@link ClassCache#L1_MAXIMUM_SIZE}，超出后按淘汰策略移除旧条目。
     */
    @Test
    void l1SizeStaysWithinLimit() {
        ClassCache<Class<?>> cache = new ClassCache<>(type -> type);
        int total = ClassCache.L1_MAXIMUM_SIZE * 2;
        for (int i = 0; i < total; i++) {
            DetachedClassLoader loader = DetachedClassLoader.blockingResources();
            cache.get(loader.define(ResolverDeclarationOrderEntity.class));
        }

        assertTrue(cache.l1Size() <= ClassCache.L1_MAXIMUM_SIZE,
                "L1 条目数应不超过上限，实际 " + cache.l1Size());
    }
}
