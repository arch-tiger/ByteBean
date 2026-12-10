package io.github.archtiger.bytebean.core.invoker.constructor.scenario;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.fixtures.constructor.TestConstructorEntity;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.core.support.model.Holder;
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
 * 构造器领域功能测试（DF-001 ~ DF-009）。
 * <p>
 * 依据 {@code docs/core/测试用例/ConstructorInvoker测试用例.md} 第三部分：
 * 聚合入口与两条基础实现入口交叉验证，以及反复创建的过程性行为。
 */
class ConstructorInvokerScenarioTest {

    private ConstructorAccessors accessors;
    private ConstructorInvoker byteCodeInvoker;
    private ConstructorInvoker handleInvoker;

    @BeforeEach
    void setUp() {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(TestConstructorEntity.class);
        assertFalse(holder.isEmpty(), "夹具 A 应返回非空 Holder");
        accessors = Objects.requireNonNull(holder.value());

        ConstructorInvoker byteCode = ConstructorByteCodeInvoker.of(TestConstructorEntity.class);
        assertNotNull(byteCode, "夹具 A 的字节码入口应构建成功");
        byteCodeInvoker = byteCode;

        ConstructorInvoker handle = ConstructorHandleInvoker.of(TestConstructorEntity.class);
        assertNotNull(handle, "夹具 A 的 Handle 入口应构建成功");
        handleInvoker = handle;
    }

    private List<TestConstructorEntity> createViaAllEntries(int index, Object... args) {
        List<TestConstructorEntity> instances = new ArrayList<>(3);
        instances.add((TestConstructorEntity) accessors.newInstance(index, args));
        instances.add((TestConstructorEntity) byteCodeInvoker.newInstance(index, args));
        instances.add((TestConstructorEntity) handleInvoker.newInstance(index, args));
        return instances;
    }

    private static void assertDistinctInstances(List<TestConstructorEntity> instances) {
        for (int i = 0; i < instances.size(); i++) {
            assertNotNull(instances.get(i), "创建入口应返回非空实例");
            for (int j = i + 1; j < instances.size(); j++) {
                assertNotSame(instances.get(i), instances.get(j), "各入口 / 各次创建应返回独立实例");
            }
        }
    }

    /**
     * DF-001：无参创建在聚合入口与两条基础实现入口结果一致。
     */
    @Test
    void df001_noArgCreationConsistentAcrossEntries() {
        List<TestConstructorEntity> instances = new ArrayList<>();
        instances.add((TestConstructorEntity) accessors.newInstance());
        instances.add((TestConstructorEntity) byteCodeInvoker.newInstance());
        instances.add((TestConstructorEntity) handleInvoker.newInstance());
        instances.addAll(createViaAllEntries(accessors.getConstructorIndexByParamTypes()));

        assertEquals(6, instances.size());
        assertDistinctInstances(instances);
        for (TestConstructorEntity entity : instances) {
            assertEquals(0, entity.getIntValue());
            assertEquals(0L, entity.getLongValue());
            assertNull(entity.getStringValue());
        }
    }

    /**
     * DF-002：单参基本类型创建在三入口结果一致。
     */
    @Test
    void df002_singlePrimitiveArgumentCreationConsistentAcrossEntries() {
        int index = accessors.getConstructorIndexByParamTypes(int.class);
        assertTrue(index >= 0, "(int) 构造器应可索引");

        List<TestConstructorEntity> instances = createViaAllEntries(index, 42);
        assertDistinctInstances(instances);
        for (TestConstructorEntity entity : instances) {
            assertEquals(42, entity.getIntValue());
            assertEquals(0L, entity.getLongValue());
        }
    }

    /**
     * DF-003：基本取值与包装取值在三入口拆箱结果一致。
     */
    @Test
    void df003_boxedArgumentsUnboxedConsistentlyAcrossEntries() {
        int intIndex = accessors.getConstructorIndexByParamTypes(int.class);
        int booleanIndex = accessors.getConstructorIndexByParamTypes(boolean.class);
        assertTrue(intIndex >= 0 && booleanIndex >= 0, "目标构造器应可索引");

        List<TestConstructorEntity> intEntities = createViaAllEntries(intIndex, Integer.valueOf(100));
        assertDistinctInstances(intEntities);
        for (TestConstructorEntity entity : intEntities) {
            assertEquals(100, entity.getIntValue());
        }

        List<TestConstructorEntity> booleanEntities = createViaAllEntries(booleanIndex, Boolean.TRUE);
        assertDistinctInstances(booleanEntities);
        for (TestConstructorEntity entity : booleanEntities) {
            assertTrue(entity.isBooleanValue());
        }

        TestConstructorEntity withPrimitive = (TestConstructorEntity) accessors.newInstance(intIndex, 100);
        assertEquals(100, withPrimitive.getIntValue(), "包装取值与基本取值应得到相同字段");
    }

    /**
     * DF-004：单参引用类型创建在三入口结果一致。
     */
    @Test
    void df004_singleReferenceArgumentCreationConsistentAcrossEntries() {
        int index = accessors.getConstructorIndexByParamTypes(String.class);
        assertTrue(index >= 0, "(String) 构造器应可索引");

        List<TestConstructorEntity> instances = createViaAllEntries(index, "test");
        assertDistinctInstances(instances);
        for (TestConstructorEntity entity : instances) {
            assertEquals("test", entity.getStringValue());
        }
    }

    /**
     * DF-005：多参基本类型创建在三入口结果一致。
     */
    @Test
    void df005_multiPrimitiveArgumentsCreationConsistentAcrossEntries() {
        int index = accessors.getConstructorIndexByParamTypes(int.class, long.class);
        assertTrue(index >= 0, "(int, long) 构造器应可索引");

        List<TestConstructorEntity> instances = createViaAllEntries(index, 10, 20L);
        assertDistinctInstances(instances);
        for (TestConstructorEntity entity : instances) {
            assertEquals(10, entity.getIntValue());
            assertEquals(20L, entity.getLongValue());
        }
    }

    /**
     * DF-006：多参包装取值在三入口拆箱结果一致。
     */
    @Test
    void df006_multiBoxedArgumentsUnboxedConsistentlyAcrossEntries() {
        int index = accessors.getConstructorIndexByParamTypes(int.class, long.class);
        assertTrue(index >= 0, "(int, long) 构造器应可索引");

        List<TestConstructorEntity> instances = createViaAllEntries(index,
                Integer.valueOf(100), Long.valueOf(200L));
        assertDistinctInstances(instances);
        for (TestConstructorEntity entity : instances) {
            assertEquals(100, entity.getIntValue());
            assertEquals(200L, entity.getLongValue());
        }

        TestConstructorEntity withPrimitives = (TestConstructorEntity) accessors.newInstance(index, 100, 200L);
        assertEquals(100, withPrimitives.getIntValue());
        assertEquals(200L, withPrimitives.getLongValue());
    }

    /**
     * DF-007：非法索引在聚合入口与两条基础实现入口被一致拦截，后续合法创建不受影响。
     */
    @Test
    void df007_invalidIndexesRejectedConsistentlyAcrossEntries() {
        List<ConstructorInvoker> entries = List.<ConstructorInvoker>of(accessors, byteCodeInvoker, handleInvoker);
        for (ConstructorInvoker entry : entries) {
            for (int invalidIndex : new int[]{-1, 1000}) {
                final int index = invalidIndex;
                assertThrows(IllegalArgumentException.class, () -> entry.newInstance(index),
                        "非法索引 " + index + " 应被统一拦截");
            }
        }

        List<TestConstructorEntity> afterFailure =
                createViaAllEntries(accessors.getConstructorIndexByParamTypes(int.class), 7);
        assertDistinctInstances(afterFailure);
    }

    /**
     * DF-008：引用参数为空时三入口均成功创建，实例数据只由本次入参决定。
     */
    @Test
    void df008_nullReferenceArgumentCreationConsistentAcrossEntries() {
        int index = accessors.getConstructorIndexByParamTypes(String.class);
        assertTrue(index >= 0, "(String) 构造器应可索引");

        List<TestConstructorEntity> instances = createViaAllEntries(index, (Object) null);
        assertDistinctInstances(instances);
        for (TestConstructorEntity entity : instances) {
            assertNull(entity.getStringValue());
        }
    }

    /**
     * DF-009：同一索引跨入口反复创建返回独立实例，失败调用不污染后续创建。
     */
    @Test
    void df009_repeatedCreationAcrossEntriesKeepsInstancesIndependent() {
        List<ConstructorInvoker> entries = List.<ConstructorInvoker>of(accessors, byteCodeInvoker, handleInvoker);
        int intIndex = accessors.getConstructorIndexByParamTypes(int.class);
        int twoArgIndex = accessors.getConstructorIndexByParamTypes(int.class, long.class);
        assertTrue(intIndex >= 0 && twoArgIndex >= 0, "目标构造器应可索引");

        List<TestConstructorEntity> firstRound = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            firstRound.add((TestConstructorEntity) entries.get(i % entries.size()).newInstance(intIndex, 7));
        }
        assertDistinctInstances(firstRound);

        assertThrows(RuntimeException.class, () -> accessors.newInstance(twoArgIndex, 1),
                "参数数量不符的调用应被拦截");

        List<TestConstructorEntity> secondRound = new ArrayList<>();
        for (ConstructorInvoker entry : entries) {
            secondRound.add((TestConstructorEntity) entry.newInstance(intIndex, 9));
        }
        assertDistinctInstances(secondRound);

        List<TestConstructorEntity> all = new ArrayList<>(firstRound);
        all.addAll(secondRound);
        assertDistinctInstances(all);
        for (TestConstructorEntity entity : firstRound) {
            assertEquals(7, entity.getIntValue(), "失败调用不得污染既有实例");
        }
        for (TestConstructorEntity entity : secondRound) {
            assertEquals(9, entity.getIntValue(), "失败调用后的实例字段只由本次入参决定");
        }
    }
}
