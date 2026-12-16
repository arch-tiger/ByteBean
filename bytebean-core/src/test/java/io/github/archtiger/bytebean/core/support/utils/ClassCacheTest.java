package io.github.archtiger.bytebean.core.support.utils;

import io.github.archtiger.bytebean.core.fixtures.loader.DetachedClassLoader;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeclarationOrderEntity;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ClassCache} 单层弱引用缓存行为测试。
 */
class ClassCacheTest {

    /**
     * CL-001：外部仍持有强引用时，GC 后返回同一实例且不重新加载。
     */
    @Test
    void keepsIdentityWhileValueStronglyReachable() throws InterruptedException {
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
     * CL-002：无外部强引用后，Class key、缓存值与目标类加载器均可回收。
     */
    @Test
    void releasesClassKeyAndLoaderWithoutStrongReferences() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        ClassCache<Object> cache = new ClassCache<>(type -> {
            loads.incrementAndGet();
            return type;
        });

        DetachedClassLoader loader = DetachedClassLoader.blockingResources();
        WeakReference<Class<?>> classReference = new WeakReference<>(load(cache, loader));
        WeakReference<ClassLoader> loaderReference = new WeakReference<>(loader);
        loader = null;

        assertTrue(awaitCleared(cache, classReference), "无强引用后目标 Class 应可回收");
        assertTrue(awaitCleared(cache, loaderReference), "目标 ClassLoader 应可卸载");
        assertEquals(1, loads.get());
    }

    private static Class<?> load(ClassCache<Object> cache, DetachedClassLoader loader) {
        Class<?> type = loader.define(ResolverDeclarationOrderEntity.class);
        cache.get(type);
        return type;
    }

    private static boolean awaitCleared(ClassCache<?> cache, WeakReference<?> reference)
            throws InterruptedException {
        for (int i = 0; i < 60; i++) {
            System.gc();
            Thread.sleep(50);
            cache.cleanUp();
            if (reference.get() == null) {
                return true;
            }
        }
        return false;
    }
}
