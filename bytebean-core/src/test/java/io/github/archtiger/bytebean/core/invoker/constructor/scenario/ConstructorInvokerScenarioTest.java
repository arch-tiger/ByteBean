package io.github.archtiger.bytebean.core.invoker.constructor.scenario;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorAllTypesEntity;
import io.github.archtiger.bytebean.core.internal.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.internal.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.RawConstructorInvoker;
import io.github.archtiger.bytebean.core.Holder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 构造器领域功能测试（DF-001 ~ DF-009）：聚合入口与两条基础入口交叉验证。
 * 用例依据 {@code docs/core/测试用例/ConstructorInvoker测试用例.md}。
 */
class ConstructorInvokerScenarioTest {

    private ConstructorAccessors accessors;
    private RawConstructorInvoker byteCodeInvoker;
    private RawConstructorInvoker handleInvoker;

    @BeforeEach
    void setUp() {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(ConstructorAllTypesEntity.class);
        assertFalse(holder.isEmpty(), "夹具 A 应返回非空 Holder");
        accessors = Objects.requireNonNull(holder.value());

        byteCodeInvoker = ConstructorByteCodeInvoker.of(ConstructorAllTypesEntity.class);
        assertNotNull(byteCodeInvoker, "夹具 A 的字节码入口应构建成功");
        handleInvoker = ConstructorHandleInvoker.of(ConstructorAllTypesEntity.class);
        assertNotNull(handleInvoker, "夹具 A 的句柄入口应构建成功");
    }

    /** 聚合入口与基础入口不共享接口，测试内用统一函数签名做交叉验证。 */
    @FunctionalInterface
    private interface ConstructorCall {
        Object newInstance(int index, Object... args);
    }

    private List<ConstructorAllTypesEntity> createViaAllEntries(int index, Object... args) {
        List<ConstructorAllTypesEntity> instances = new ArrayList<>(3);
        instances.add((ConstructorAllTypesEntity) accessors.newInstance(index, args));
        instances.add((ConstructorAllTypesEntity) byteCodeInvoker.newInstance(index, args));
        instances.add((ConstructorAllTypesEntity) handleInvoker.newInstance(index, args));
        return instances;
    }

    private static void assertDistinctInstances(List<ConstructorAllTypesEntity> instances) {
        for (int i = 0; i < instances.size(); i++) {
            assertNotNull(instances.get(i));
            for (int j = i + 1; j < instances.size(); j++) {
                assertNotSame(instances.get(i), instances.get(j));
            }
        }
    }

    /**
     * DF-001：三入口的无参创建结果一致且实例独立。
     */
    @Test
    void df001_noArgCreationConsistentAcrossEntries() {
        List<ConstructorAllTypesEntity> instances = new ArrayList<>();
        instances.add((ConstructorAllTypesEntity) accessors.newInstance());
        instances.add((ConstructorAllTypesEntity) byteCodeInvoker.newInstance());
        instances.add((ConstructorAllTypesEntity) handleInvoker.newInstance());
        instances.addAll(createViaAllEntries(accessors.indexOfParams(new Class<?>[0])));

        assertEquals(6, instances.size());
        assertDistinctInstances(instances);
        for (ConstructorAllTypesEntity entity : instances) {
            assertEquals(0, entity.getIntValue());
            assertEquals(0L, entity.getLongValue());
            assertNull(entity.getStringValue());
        }
    }

    /**
     * DF-002：三入口单参基本类型创建结果一致。
     */
    @Test
    void df002_singlePrimitiveArgumentCreationConsistentAcrossEntries() {
        int index = accessors.indexOfParams(int.class);
        assertTrue(index >= 0);

        assertDistinctInstances(createViaAllEntries(index, 42));
        for (ConstructorAllTypesEntity entity : createViaAllEntries(index, 42)) {
            assertEquals(42, entity.getIntValue());
            assertEquals(0L, entity.getLongValue());
            assertNull(entity.getStringValue());
        }
    }

    /**
     * DF-003：三入口对基本 / 包装取值拆箱结果一致。
     */
    @Test
    void df003_boxedArgumentsUnboxedConsistentlyAcrossEntries() {
        int intIndex = accessors.indexOfParams(int.class);
        int booleanIndex = accessors.indexOfParams(boolean.class);
        assertTrue(intIndex >= 0 && booleanIndex >= 0);

        assertDistinctInstances(createViaAllEntries(intIndex, Integer.valueOf(100)));
        for (ConstructorAllTypesEntity entity : createViaAllEntries(intIndex, Integer.valueOf(100))) {
            assertEquals(100, entity.getIntValue());
        }

        assertDistinctInstances(createViaAllEntries(booleanIndex, Boolean.TRUE));
        for (ConstructorAllTypesEntity entity : createViaAllEntries(booleanIndex, Boolean.TRUE)) {
            assertTrue(entity.isBooleanValue());
        }
    }

    /**
     * DF-004：三入口单参引用类型创建结果一致。
     */
    @Test
    void df004_singleReferenceArgumentCreationConsistentAcrossEntries() {
        int index = accessors.indexOfParams(String.class);
        assertTrue(index >= 0);

        assertDistinctInstances(createViaAllEntries(index, "test"));
        for (ConstructorAllTypesEntity entity : createViaAllEntries(index, "test")) {
            assertEquals("test", entity.getStringValue());
        }
    }

    /**
     * DF-005：三入口多参基本类型创建结果一致。
     */
    @Test
    void df005_multiPrimitiveArgumentsCreationConsistentAcrossEntries() {
        int index = accessors.indexOfParams(int.class, long.class);
        assertTrue(index >= 0);

        assertDistinctInstances(createViaAllEntries(index, 10, 20L));
        for (ConstructorAllTypesEntity entity : createViaAllEntries(index, 10, 20L)) {
            assertEquals(10, entity.getIntValue());
            assertEquals(20L, entity.getLongValue());
        }
    }

    /**
     * DF-006：三入口多参包装取值拆箱结果一致。
     */
    @Test
    void df006_multiBoxedArgumentsUnboxedConsistentlyAcrossEntries() {
        int index = accessors.indexOfParams(int.class, long.class);
        assertTrue(index >= 0);

        assertDistinctInstances(createViaAllEntries(index, Integer.valueOf(100), Long.valueOf(200L)));
        for (ConstructorAllTypesEntity entity : createViaAllEntries(index, Integer.valueOf(100), Long.valueOf(200L))) {
            assertEquals(100, entity.getIntValue());
            assertEquals(200L, entity.getLongValue());
        }
    }

    /**
     * DF-007：三入口一致拦截非法索引且消息含索引，后续合法创建不受影响。
     */
    @Test
    void df007_invalidIndexesRejectedConsistentlyAcrossEntries() {
        List<ConstructorCall> entries = List.of(
                accessors::newInstance, byteCodeInvoker::newInstance, handleInvoker::newInstance);
        for (ConstructorCall entry : entries) {
            for (int invalidIndex : new int[]{-1, 1000}) {
                IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                        () -> entry.newInstance(invalidIndex));
                assertTrue(e.getMessage().contains(String.valueOf(invalidIndex)),
                        "异常消息应含索引值 " + invalidIndex);
            }
        }

        assertDistinctInstances(createViaAllEntries(accessors.indexOfParams(int.class), 7));
    }

    /**
     * DF-008：三入口引用参数为空时均创建成功，实例字段为 null。
     */
    @Test
    void df008_nullReferenceArgumentCreationConsistentAcrossEntries() {
        int index = accessors.indexOfParams(String.class);
        assertTrue(index >= 0);

        assertDistinctInstances(createViaAllEntries(index, (Object) null));
        for (ConstructorAllTypesEntity entity : createViaAllEntries(index, (Object) null)) {
            assertNull(entity.getStringValue());
        }
    }

    /**
     * DF-009：按聚合 → 字节码 → 句柄的顺序交替反复使用同一索引，失败不污染后续创建。
     */
    @Test
    void df009_repeatedCreationAcrossEntriesKeepsInstancesIndependent() {
        List<ConstructorCall> entries = List.of(
                accessors::newInstance, byteCodeInvoker::newInstance, handleInvoker::newInstance);
        int intIndex = accessors.indexOfParams(int.class);
        int twoArgIndex = accessors.indexOfParams(int.class, long.class);
        assertTrue(intIndex >= 0 && twoArgIndex >= 0);

        List<ConstructorAllTypesEntity> firstRound = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            firstRound.add((ConstructorAllTypesEntity) entries.get(i % 3).newInstance(intIndex, 7));
        }
        assertDistinctInstances(firstRound);

        assertThrows(IllegalArgumentException.class, () -> accessors.newInstance(twoArgIndex, 1));

        List<ConstructorAllTypesEntity> secondRound = new ArrayList<>();
        for (ConstructorCall entry : entries) {
            secondRound.add((ConstructorAllTypesEntity) entry.newInstance(intIndex, 9));
        }
        List<ConstructorAllTypesEntity> all = new ArrayList<>(firstRound);
        all.addAll(secondRound);
        assertDistinctInstances(all);
        for (ConstructorAllTypesEntity entity : firstRound) {
            assertEquals(7, entity.getIntValue());
        }
        for (ConstructorAllTypesEntity entity : secondRound) {
            assertEquals(9, entity.getIntValue());
        }
    }
}
