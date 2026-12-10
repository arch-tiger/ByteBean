package io.github.archtiger.bytebean.core.invoker.method.scenario;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.fixtures.method.TestMethodEntity;
import io.github.archtiger.bytebean.core.support.model.Holder;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 共享方法索引在并发首次访问与多实例交替读写下的行为一致性。
 */
class MethodInvokerConcurrencyScenarioTest {

    /**
     * DF-004：16 个执行单元同时首次定位同一类型，得到相同索引与各自独立的读写结果。
     */
    @Test
    void df004ConcurrentFirstLookupConsistency() throws Exception {
        int threadCount = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CyclicBarrier ready = new CyclicBarrier(threadCount);
        CountDownLatch done = new CountDownLatch(threadCount);
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        List<Integer> getIndexes = new CopyOnWriteArrayList<>();
        List<Integer> setIndexes = new CopyOnWriteArrayList<>();

        try {
            for (int i = 0; i < threadCount; i++) {
                final int expectedValue = i + 1;
                pool.execute(() -> {
                    try {
                        ready.await();
                        MethodAccessors accessors = accessors(TestMethodEntity.class);
                        int getIndex = accessors.getMethodIndexByNameAndParamTypes("getInt");
                        int setIndex = accessors.getMethodIndexByNameAndParamTypes("setInt", int.class);
                        assertTrue(getIndex >= 0 && setIndex >= 0, "读写方法应可定位");

                        TestMethodEntity entity = new TestMethodEntity();
                        accessors.invokeInt1(setIndex, entity, expectedValue);
                        assertEquals(expectedValue, accessors.intInvoke(getIndex, entity));
                        getIndexes.add(getIndex);
                        setIndexes.add(setIndex);
                    } catch (Throwable t) {
                        failures.add(t);
                    } finally {
                        done.countDown();
                    }
                });
            }
            assertTrue(done.await(30, TimeUnit.SECONDS), "并发首次定位超时");
        } finally {
            pool.shutdownNow();
        }

        assertTrue(failures.isEmpty(), () -> "并发首次定位失败: " + failures);
        assertEquals(threadCount, getIndexes.size());
        assertEquals(threadCount, setIndexes.size());
        assertEquals(1, new HashSet<>(getIndexes).size());
        assertEquals(1, new HashSet<>(setIndexes).size());
    }

    /**
     * DF-005：8 个执行单元共享索引，在两个独立实例上交替读写 50 轮互不串扰。
     */
    @Test
    void df005ConcurrentMultipleInstanceReadWrite() throws Exception {
        int threadCount = 8;
        int rounds = 50;
        MethodAccessors accessors = accessors(TestMethodEntity.class);
        int getIndex = accessors.getMethodIndexByNameAndParamTypes("getInt");
        int setIndex = accessors.getMethodIndexByNameAndParamTypes("setInt", int.class);
        assertTrue(getIndex >= 0 && setIndex >= 0, "读写方法应可定位");

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CyclicBarrier ready = new CyclicBarrier(threadCount);
        CountDownLatch done = new CountDownLatch(threadCount);
        List<Throwable> failures = new CopyOnWriteArrayList<>();

        try {
            for (int worker = 0; worker < threadCount; worker++) {
                final int workerId = worker;
                pool.execute(() -> {
                    try {
                        ready.await();
                        TestMethodEntity first = new TestMethodEntity();
                        TestMethodEntity second = new TestMethodEntity();
                        for (int round = 0; round < rounds; round++) {
                            int firstValue = workerId * 1000 + round;
                            int secondValue = firstValue + 500;
                            accessors.invokeInt1(setIndex, first, firstValue);
                            assertEquals(firstValue, accessors.intInvoke(getIndex, first));
                            accessors.invokeInt1(setIndex, second, secondValue);
                            assertEquals(secondValue, accessors.intInvoke(getIndex, second));
                        }
                    } catch (Throwable t) {
                        failures.add(t);
                    } finally {
                        done.countDown();
                    }
                });
            }
            assertTrue(done.await(30, TimeUnit.SECONDS), "并发多实例读写超时");
        } finally {
            pool.shutdownNow();
        }

        assertTrue(failures.isEmpty(), () -> "并发多实例读写失败: " + failures);
    }

    /**
     * 获取目标类的统一索引入口。
     *
     * @param target 目标类
     * @return 非空入口
     */
    private static MethodAccessors accessors(Class<?> target) {
        Holder<MethodAccessors> holder = MethodAccessors.of(target);
        assertTrue(holder.nonEmpty(), "目标类应可定位方法: " + target.getName());
        return holder.value();
    }
}
