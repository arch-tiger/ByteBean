package io.github.archtiger.bytebean.core.internal.support.utils;

import io.github.archtiger.bytebean.core.fixtures.loader.DetachedClassLoader;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeclarationOrderEntity;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 各使用点直接持有的 Caffeine 弱引用类缓存行为测试（Class key，弱键弱值）。
 */
class ClassCacheTest {

    /**
     * CL-001：外部仍持有强引用时，GC 后返回同一实例且不重新加载。
     */
    @Test
    void keepsIdentityWhileValueStronglyReachable() throws InterruptedException {
        AtomicInteger loads = new AtomicInteger();
        Function<Class<?>, Object> loader = type -> {
            loads.incrementAndGet();
            return new Object();
        };
        Cache<Class<?>, Object> cache = Caffeine.newBuilder().weakKeys().weakValues().build();

        Object first = cache.get(String.class, loader);
        for (int i = 0; i < 3; i++) {
            System.gc();
            Thread.sleep(20);
            assertSame(first, cache.get(String.class, loader));
        }
        assertEquals(1, loads.get());
    }

    /**
     * CL-002：无外部强引用后，Class key、缓存值与目标类加载器均可回收。
     */
    @Test
    void releasesClassKeyAndLoaderWithoutStrongReferences() throws Exception {
        Cache<Class<?>, Object> cache = Caffeine.newBuilder().weakKeys().weakValues().build();

        DetachedClassLoader loader = DetachedClassLoader.blockingResources();
        WeakReference<Class<?>> classReference = new WeakReference<>(load(cache, loader));
        WeakReference<ClassLoader> loaderReference = new WeakReference<>(loader);
        loader = null;

        assertTrue(awaitCleared(classReference), "无强引用后目标 Class 应可回收");
        assertTrue(awaitCleared(loaderReference), "目标 ClassLoader 应可卸载");
    }

    private static Class<?> load(Cache<Class<?>, Object> cache, DetachedClassLoader loader) {
        Class<?> type = loader.define(ResolverDeclarationOrderEntity.class);
        cache.get(type, value -> value);
        return type;
    }

    private static boolean awaitCleared(WeakReference<?> reference) throws InterruptedException {
        for (int i = 0; i < 60; i++) {
            System.gc();
            Thread.sleep(50);
            if (reference.get() == null) {
                return true;
            }
        }
        return false;
    }
}
