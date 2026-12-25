package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.fixtures.field.ConcurrentFirstUseEntity;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FieldByteCodeInvoker} 极端边界测试（字节码路径镜像文件）。
 * <p>
 * 承载 {@code FieldInvokerBoundaryMirrorTests} 中的 EB-001 ~ EB-057，并直接承载并发首次使用的 EB-058。
 */
class FieldByteCodeInvokerBoundaryTest extends FieldInvokerBoundaryMirrorTests {

    @Override
    protected FieldInvoker createInvoker(Class<?> targetClass) {
        return FieldByteCodeInvoker.of(targetClass).orElse(null);
    }

    /**
     * EB-058：16 个执行单元并发首次使用同一类型时只定义一个生成类，不重复定义隐藏类。
     */
    @Test
    void eb058ConcurrentFirstUseDefinesSingleGeneratedClass() throws Exception {
        final int threadCount = 16;
        final ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        final CyclicBarrier ready = new CyclicBarrier(threadCount);
        final CountDownLatch done = new CountDownLatch(threadCount);
        final Set<Class<?>> generatedClasses = ConcurrentHashMap.newKeySet();
        final List<Throwable> failures = new CopyOnWriteArrayList<>();

        try {
            for (int i = 0; i < threadCount; i++) {
                pool.execute(() -> {
                    try {
                        ready.await();
                        FieldInvoker invoker = FieldByteCodeInvoker.of(ConcurrentFirstUseEntity.class).orElse(null);
                        assertNotNull(invoker, "并发首次使用应取得访问器");
                        generatedClasses.add(invoker.getClass());
                    } catch (Throwable t) {
                        failures.add(t);
                    } finally {
                        done.countDown();
                    }
                });
            }
            assertTrue(done.await(30, TimeUnit.SECONDS), "并发首次生成超时");
        } finally {
            pool.shutdownNow();
        }

        assertTrue(failures.isEmpty(), () -> "并发首次生成失败: " + failures);
        assertEquals(1, generatedClasses.size(), () -> "生成了多个隐藏类: " + generatedClasses);
    }
}
