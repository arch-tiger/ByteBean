package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOverThresholdEntity;
import com.github.archtiger.bytebean.core.fixtures.constructor.TestConstructorEntity;
import com.github.archtiger.bytebean.core.fixtures.resolver.ResolverAbstractEntity;
import com.github.archtiger.bytebean.core.fixtures.resolver.ResolverEnumFixture;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import com.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ConstructorAccessors} 聚合层完整功能测试（FT-001 ~ FT-010）。
 * <p>
 * 依据 {@code ../../../../docs/core/测试用例/ConstructorAccessors测试用例.md}，本文件承载聚合层自身职责：
 * 工厂创建、缓存、索引查询（两种入口）、实例化（单参/多参/无参）、策略选择与回退、
 * 两条策略路径等价、类级硬约束（abstract / enum）。
 * <p>
 * 边界测试统一放在 {@link ConstructorAccessorsBoundaryTest}，本文件不放 EB 用例。
 */
class ConstructorAccessorsTest {

    // ==================== 工具方法 ====================

    /**
     * 通过反射读取聚合层底层 invoker 的运行时类型，用于观察策略选择。
     * <p>
     * {@link ConstructorAccessors} 未公开底层策略字段，这是用例文档明确规定的观察点，
     * 不额外断言其他实现细节。
     */
    private static ConstructorInvoker underlyingInvokerOf(ConstructorAccessors accessors) {
        try {
            Field field = ConstructorAccessors.class.getDeclaredField("constructorInvoker");
            field.setAccessible(true);
            return (ConstructorInvoker) field.get(accessors);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("读取底层 invoker 字段失败", e);
        }
    }

    // ==================== FT-001 ~ FT-002：工厂创建与缓存 ====================

    /**
     * FT-001：of() 对含可访问构造器的类返回非 null。
     */
    @Test
    void ft001_ofReturnsNonNullForEntityWithConstructors() {
        ConstructorAccessors accessors = Objects.requireNonNull(ConstructorAccessors.of(TestConstructorEntity.class)).value();
        assertNotNull(accessors, "含可访问构造器的类应返回非 null 访问器");
    }

    /**
     * FT-002：of() 按目标类缓存。
     */
    @Test
    void ft002_ofCachesByTargetClass() {
        ConstructorAccessors first = Objects.requireNonNull(ConstructorAccessors.of(TestConstructorEntity.class)).value();
        ConstructorAccessors second = Objects.requireNonNull(ConstructorAccessors.of(TestConstructorEntity.class)).value();
        assertNotNull(first);
        assertSame(first, second, "同一目标类应命中缓存返回同一实例");
    }

    // ==================== FT-003 ~ FT-004：索引查询 ====================

    /**
     * FT-003：getConstructorIndex(Class...) 精确匹配。
     */
    @Test
    void ft003_getConstructorIndexByParamTypesMatches() {
        ConstructorAccessors accessors = Objects.requireNonNull(ConstructorAccessors.of(TestConstructorEntity.class)).value();

        int intCtorIndex = accessors.getConstructorIndex(int.class);
        assertTrue(intCtorIndex >= 0, "int 构造器应有有效索引");

        // 验证索引可用于实例化
        Object instance = accessors.newInstance(intCtorIndex, 42);
        assertNotNull(instance);
    }

    /**
     * FT-004：getConstructorIndex(Constructor) 通过反射 Constructor 查索引。
     */
    @Test
    void ft004_getConstructorIndexByReflectConstructorWorks() throws Exception {
        ConstructorAccessors accessors = Objects.requireNonNull(ConstructorAccessors.of(TestConstructorEntity.class)).value();

        java.lang.reflect.Constructor<?> ctor = TestConstructorEntity.class.getDeclaredConstructor(int.class);
        int byCtor = accessors.getConstructorIndex(ctor);
        int byTypes = accessors.getConstructorIndex(int.class);

        assertTrue(byCtor >= 0);
        assertEquals(byTypes, byCtor, "反射 Constructor 查询应与 Class... 查询命中同一索引");
    }

    // ==================== FT-005：实例化 ====================

    /**
     * FT-005：统一索引调用单参 / 多参 / 无参构造器实例化。
     */
    @Test
    void ft005_instantiateViaUnifiedIndex() {
        ConstructorAccessors accessors = Objects.requireNonNull(ConstructorAccessors.of(TestConstructorEntity.class)).value();

        // 无参
        Object noArg = accessors.newInstance();
        assertNotNull(noArg);

        // 单参 int
        int intIdx = accessors.getConstructorIndex(int.class);
        TestConstructorEntity byInt = (TestConstructorEntity) accessors.newInstance(intIdx, 99);
        assertEquals(99, byInt.getIntValue());

        // 多参 (int, long)
        int twoArgIdx = accessors.getConstructorIndex(int.class, long.class);
        TestConstructorEntity byTwo = (TestConstructorEntity) accessors.newInstance(twoArgIdx, 1, 2L);
        assertEquals(1, byTwo.getIntValue());
        assertEquals(2L, byTwo.getLongValue());

        // 单参 String
        int strIdx = accessors.getConstructorIndex(String.class);
        TestConstructorEntity byStr = (TestConstructorEntity) accessors.newInstance(strIdx, "hello");
        assertEquals("hello", byStr.getStringValue());
    }

    // ==================== FT-006 ~ FT-007：策略选择与回退 ====================

    /**
     * FT-006：小规模构造器优先选中字节码策略。
     * <p>
     * 体积预算评分 {@code constructorByteCodeBudgetScore(N, ΣK) ≤ 1.0} 时选中 ByteCode。
     * TestConstructorEntity 构造器数 ≤ 20 且参数数有限，score 远低于预算，
     * 始终走 ByteCode 路径。
     */
    @Test
    void ft006_smallConstructorEntityPrefersByteCodeStrategy() {
        assertTrue(TestConstructorEntity.class.getDeclaredConstructors().length <= 20,
                "夹具构造器数应在小规模范围");

        ConstructorAccessors accessors = Objects.requireNonNull(ConstructorAccessors.of(TestConstructorEntity.class)).value();
        assertTrue(underlyingInvokerOf(accessors) instanceof ConstructorByteCodeInvoker,
                "体积预算安全区应选中字节码路径，实际 " + underlyingInvokerOf(accessors).getClass().getName());
    }

    /**
     * FT-007：仅构造器数 > 阈值但参数极少时仍走 ByteCode 路径。
     * <p>
     * 原硬编码阈值 20 过于保守，21 个单参构造器（ΣK=21）经体积预算评分
     * {@code constructorByteCodeBudgetScore(21, 21)} ≈ 0.014，远低于预算 1.0，
     * 不再触发降级。降级触发条件为「分支数 × 每构造器参数数」乘积推高 score 至 1.0 以上。
     */
    @Test
    void ft007_overCountButFewParamsStillSelectsByteCode() {
        // 21 单参构造器：N=21, ΣK=21，估算体积=47+26×21+10×21=803，score≈0.014
        double score = ByteCodeBudgetScore.constructorByteCodeBudgetScore(21, 21);
        assertTrue(score <= 1.0, "21 单参构造器 score=" + score + " 应在安全区");

        ConstructorAccessors accessors = Objects.requireNonNull(ConstructorAccessors.of(ConstructorOverThresholdEntity.class)).value();
        assertTrue(underlyingInvokerOf(accessors) instanceof ConstructorByteCodeInvoker,
                "参数极少时仍应走 ByteCode，实际 " + underlyingInvokerOf(accessors).getClass().getName());

        // 对外行为仍一致
        int intIdx = accessors.getConstructorIndex(int.class);
        Object instance = accessors.newInstance(intIdx, 42);
        assertEquals(42, ((ConstructorOverThresholdEntity) instance).getValue());
    }

    // ==================== FT-008：两条策略路径等价 ====================

    /**
     * FT-008：两条策略路径实例化同一批构造器，实例字段一致。
     */
    @Test
    void ft008_bothStrategyPathsProduceEquivalentInstances() {
        Class<?> targetClass = TestConstructorEntity.class;
        ConstructorByteCodeInvoker byteCodeInvoker = ConstructorByteCodeInvoker.of(targetClass);
        ConstructorHandleInvoker handleInvoker = ConstructorHandleInvoker.of(targetClass);
        ConstructorAccessors accessors = Objects.requireNonNull(ConstructorAccessors.of(targetClass)).value();
        assertNotNull(byteCodeInvoker);
        assertNotNull(handleInvoker);

        // int 构造器
        int intIdx = accessors.getConstructorIndex(int.class);
        TestConstructorEntity byByteCode = (TestConstructorEntity) byteCodeInvoker.newInstance(intIdx, 42);
        TestConstructorEntity byHandle = (TestConstructorEntity) handleInvoker.newInstance(intIdx, 42);
        assertEquals(byByteCode.getIntValue(), byHandle.getIntValue());
        assertEquals(42, byHandle.getIntValue());

        // (int, long) 构造器
        int twoIdx = accessors.getConstructorIndex(int.class, long.class);
        TestConstructorEntity bcTwo = (TestConstructorEntity) byteCodeInvoker.newInstance(twoIdx, 1, 2L);
        TestConstructorEntity mhTwo = (TestConstructorEntity) handleInvoker.newInstance(twoIdx, 1, 2L);
        assertEquals(bcTwo.getIntValue(), mhTwo.getIntValue());
        assertEquals(bcTwo.getLongValue(), mhTwo.getLongValue());

        // String 构造器
        int strIdx = accessors.getConstructorIndex(String.class);
        TestConstructorEntity bcStr = (TestConstructorEntity) byteCodeInvoker.newInstance(strIdx, "abc");
        TestConstructorEntity mhStr = (TestConstructorEntity) handleInvoker.newInstance(strIdx, "abc");
        assertEquals(bcStr.getStringValue(), mhStr.getStringValue());

        // 8 参构造器
        int eightIdx = accessors.getConstructorIndex(byte.class, short.class, int.class, long.class,
                float.class, double.class, boolean.class, char.class);
        Object bcEight = byteCodeInvoker.newInstance(eightIdx,
                (byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A');
        Object mhEight = handleInvoker.newInstance(eightIdx,
                (byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A');
        assertEquals(((TestConstructorEntity) bcEight).getByteValue(),
                ((TestConstructorEntity) mhEight).getByteValue());
        assertEquals(((TestConstructorEntity) bcEight).getCharValue(),
                ((TestConstructorEntity) mhEight).getCharValue());
    }

    // ==================== FT-009 ~ FT-010：类级硬约束 ====================

    /**
     * FT-009：abstract 类在解析阶段抛 IllegalArgumentException（透明传播）。
     */
    @Test
    void ft009_abstractClassRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverAbstractEntity.class),
                "abstract 类应在解析阶段被拒绝");
    }

    /**
     * FT-010：enum 类在解析阶段抛 IllegalArgumentException。
     */
    @Test
    void ft010_enumClassRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverEnumFixture.class),
                "enum 类应在解析阶段被拒绝");
    }
}
