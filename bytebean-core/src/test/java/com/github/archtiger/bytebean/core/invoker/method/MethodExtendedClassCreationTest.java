package com.github.archtiger.bytebean.core.invoker.method;

import com.github.archtiger.bytebean.core.bytecode.method.MethodByteCodeInvokerGenerator;
import com.github.archtiger.bytebean.core.support.model.MethodInvokerResult;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 测试方法访问器的并发创建和缓存机制
 *
 * @author ArchTiger
 * @date 2026/1/14 23:37
 */
class MethodExtendedClassCreationTest {
    /**
     * 测试多线程环境下对同一个类并发调用 generate 的场景
     * 验证缓存的并发访问是否安全
     * <p>
     * 测试策略：
     * 1. 使用高并发（500线程）同时调用 generate
     * 2. 使用 CountDownLatch 确保所有线程真正同时访问 generate 方法
     * 3. 验证所有调用都成功且返回相同的缓存结果
     * 4. 测试 computeIfAbsent 在高并发下的行为（只有一个线程会创建类，其他获取缓存）
     */
    @Test
    void testConcurrentGenerationForSameClass() throws Exception {
        final Class<?> testClass = TestMethodEntity.class;
        final int threadCount = 500;
        final long timeoutSeconds = 30;

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch completionLatch = new CountDownLatch(threadCount);

        List<Throwable> exceptions = new CopyOnWriteArrayList<>();
        List<MethodInvokerResult> results = new CopyOnWriteArrayList<>();

        // 创建所有任务，等待启动信号
        List<Thread> threads = new ArrayList<>();
        CountDownLatch readyLatch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            Thread thread = new Thread(() -> {
                try {
                    // 标记线程已就绪
                    readyLatch.countDown();
                    // 等待所有线程就绪后同时启动
                    startLatch.await();

                    // 每个线程只调用一次 generate，确保真正的并发访问
                    MethodInvokerResult result = MethodByteCodeInvokerGenerator.generate(testClass);
                    assertNotNull(result, "Result should not be null");
                    assertTrue(result.ok(), "Result should be success");
                    assertNotNull(result.methodInvokerClass(), "Invoker class should not be null");
                    results.add(result);
                } catch (Throwable t) {
                    exceptions.add(t);
                } finally {
                    completionLatch.countDown();
                }
            });
            threads.add(thread);
            thread.start();
        }

        // 等待所有线程都进入就绪状态（阻塞在 startLatch.await()）
        readyLatch.await();
        // 此时所有500个线程都已经启动并阻塞在 startLatch.await()
        // 立即释放锁，所有线程同时开始执行
        startLatch.countDown();

        // 等待所有任务完成（带超时）
        boolean completed = completionLatch.await(timeoutSeconds, TimeUnit.SECONDS);
        if (!completed) {
            // 强制中断所有线程
            threads.forEach(Thread::interrupt);
            fail("Test timed out after " + timeoutSeconds + " seconds");
        }

        // 等待所有线程结束
        for (Thread thread : threads) {
            thread.join(5000);
        }

        // 验证没有异常发生
        if (!exceptions.isEmpty()) {
            exceptions.forEach(t -> t.printStackTrace());
            fail("Concurrent generation failed with " + exceptions.size() + " exceptions");
        }

        // 验证所有调用都成功
        assertEquals(threadCount, results.size(),
                "Expected " + threadCount + " results, got " + results.size());

        // 验证所有返回的是相同的 methodInvokerClass（因为使用了缓存）
        Class<?> firstInvokerClass = results.get(0).methodInvokerClass();
        for (MethodInvokerResult result : results) {
            assertEquals(firstInvokerClass, result.methodInvokerClass(),
                    "All results should return the same cached invoker class");
        }
    }


}
