package io.github.archtiger.bytebean.extensions.copier.scenario;

import io.github.archtiger.bytebean.extensions.copier.BeanCopier;
import io.github.archtiger.bytebean.extensions.copier.Converter;
import io.github.archtiger.bytebean.extensions.copier.ConverterRegistry;
import io.github.archtiger.bytebean.extensions.fixtures.entity.IdNameTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.RecordTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SourceBeanEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SourceRecordEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.TargetBeanEntity;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BeanCopier 并发场景测试（DF-001 ~ DF-004）。
 * <p>
 * 用例定义见 docs/extensions/测试用例/BeanCopier场景测试用例.md。
 */
class BeanCopierConcurrencyScenarioTest {

    private static final int THREADS = 8;

    /** DF-001 */
    @Test
    void sharedCacheParallelBeanCopy_shouldKeepResultsIndependent() throws Exception {
        final int rounds = 200;
        final ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        final CountDownLatch start = new CountDownLatch(1);
        try {
            final List<Future<List<String>>> futures = new ArrayList<>();
            for (int t = 0; t < THREADS; t++) {
                final int threadIndex = t;
                futures.add(pool.submit(() -> {
                    start.await();
                    final List<String> actual = new ArrayList<>(rounds);
                    for (int r = 0; r < rounds; r++) {
                        final SourceBeanEntity origin = new SourceBeanEntity();
                        origin.setName("t" + threadIndex + "-" + r);
                        origin.setAge(threadIndex * 1000 + r);
                        origin.setEnabled(true);

                        final TargetBeanEntity target = new TargetBeanEntity();
                        target.setName("old");
                        target.setAge(-1);

                        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);
                        actual.add(copied.getName() + ":" + copied.getAge());
                    }
                    return actual;
                }));
            }

            start.countDown();
            for (int t = 0; t < THREADS; t++) {
                final List<String> actual = futures.get(t).get();
                assertEquals(rounds, actual.size());
                for (int r = 0; r < rounds; r++) {
                    assertEquals("t" + t + "-" + r + ":" + (t * 1000 + r), actual.get(r));
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /** DF-002 */
    @Test
    void mixedRegistryParallelBeanCopy_shouldNotLeakConverterEffect() throws Exception {
        final int rounds = 200;
        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::toUpperCase));
        final ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        final CountDownLatch start = new CountDownLatch(1);
        try {
            final List<Future<List<String>>> futures = new ArrayList<>();
            for (int t = 0; t < THREADS; t++) {
                final int threadIndex = t;
                futures.add(pool.submit(() -> {
                    start.await();
                    final List<String> actual = new ArrayList<>(rounds);
                    for (int r = 0; r < rounds; r++) {
                        final SourceBeanEntity origin = new SourceBeanEntity();
                        origin.setName("t" + threadIndex + "-" + r);

                        final TargetBeanEntity target = new TargetBeanEntity();
                        target.setName("old");

                        final TargetBeanEntity copied = threadIndex % 2 == 0
                                ? BeanCopier.copyInto(origin, target)
                                : BeanCopier.copyInto(origin, target, registry);
                        actual.add(copied.getName());
                    }
                    return actual;
                }));
            }

            start.countDown();
            for (int t = 0; t < THREADS; t++) {
                final List<String> actual = futures.get(t).get();
                assertEquals(rounds, actual.size());
                for (int r = 0; r < rounds; r++) {
                    final String raw = "t" + t + "-" + r;
                    final String expected = t % 2 == 0 ? raw : raw.toUpperCase();
                    assertEquals(expected, actual.get(r));
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /** DF-003 */
    @Test
    void coldCacheParallelCopyInto_shouldRebuildPlanSafely() throws Exception {
        final int rounds = 50;
        final ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        final CountDownLatch start = new CountDownLatch(1);
        try {
            final List<Future<List<String>>> futures = new ArrayList<>();
            for (int t = 0; t < THREADS; t++) {
                final int threadIndex = t;
                futures.add(pool.submit(() -> {
                    start.await();
                    final List<String> actual = new ArrayList<>(rounds);
                    for (int r = 0; r < rounds; r++) {
                        final SourceRecordEntity origin = new SourceRecordEntity(
                                "t" + threadIndex + "-" + r, threadIndex * 1000 + r, true, "extra");
                        final IdNameTargetEntity target = new IdNameTargetEntity();

                        final IdNameTargetEntity copied = BeanCopier.copyInto(origin, target);
                        actual.add(copied.getName() + ":" + copied.getId());
                    }
                    return actual;
                }));
            }

            start.countDown();
            for (int t = 0; t < THREADS; t++) {
                final List<String> actual = futures.get(t).get();
                assertEquals(rounds, actual.size());
                for (int r = 0; r < rounds; r++) {
                    assertEquals("t" + t + "-" + r + ":" + (t * 1000 + r), actual.get(r));
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /** DF-004 */
    @Test
    void parallelRecordRebuild_shouldReturnDistinctInstances() throws Exception {
        final int rounds = 50;
        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::trim));
        final ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        final CountDownLatch start = new CountDownLatch(1);
        try {
            final List<Future<List<RecordTargetEntity>>> futures = new ArrayList<>();
            for (int t = 0; t < THREADS; t++) {
                final int threadIndex = t;
                futures.add(pool.submit(() -> {
                    start.await();
                    final List<RecordTargetEntity> actual = new ArrayList<>(rounds);
                    for (int r = 0; r < rounds; r++) {
                        final SourceRecordEntity origin = new SourceRecordEntity(
                                " t" + threadIndex + "-" + r + " ", threadIndex * 1000 + r, true, "extra");
                        actual.add(BeanCopier.copy(origin, RecordTargetEntity.class, registry));
                    }
                    return actual;
                }));
            }

            start.countDown();
            final Set<RecordTargetEntity> identities =
                    Collections.newSetFromMap(new IdentityHashMap<>());
            for (int t = 0; t < THREADS; t++) {
                final List<RecordTargetEntity> actual = futures.get(t).get();
                assertEquals(rounds, actual.size());
                for (int r = 0; r < rounds; r++) {
                    final RecordTargetEntity copied = actual.get(r);
                    assertEquals("t" + t + "-" + r, copied.name());
                    assertEquals(t * 1000 + r, copied.age());
                    assertNull(copied.city());
                    assertTrue(identities.add(copied));
                }
            }
            assertEquals(THREADS * rounds, identities.size());
        } finally {
            pool.shutdownNow();
        }
    }
}
