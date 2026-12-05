package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import com.github.archtiger.bytebean.core.fixtures.field.DynamicFieldFixtureFactory;
import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FieldAccessors} 聚合层极端边界测试（EB-001 ~ EB-008）。
 * <p>
 * 依据 {@code ../../../../docs/core/测试用例/FieldAccessors测试用例.md}，本文件承载聚合层边界行为：
 * 非法统一索引、特化 API 非法索引、查询 null、类级参数快速失败。
 * 基础 invoker 的边界测试由 {@code FieldByteCodeInvokerBoundaryTest} / {@code FieldVarHandleInvokerBoundaryTest} 承载。
 */
class FieldAccessorsBoundaryTest {

    // ==================== EB-001 ~ EB-003：统一索引非法 ====================

    /**
     * EB-001：统一索引负数 → IllegalArgumentException。
     * <p>
     * 聚合层所有读写入口都要先做索引校验再路由，负数索引不得漏过。
     */
    @Test
    void eb001_negativeUnifiedIndexThrowsIllegalArgument() {
        FieldAccessors accessors = FieldAccessors.of(AllTypesFieldTestEntity.class);
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.get(-1, entity));
        assertTrue(ex.getMessage().contains("-1"),
                "异常消息应包含索引值 -1，实际：" + ex.getMessage());
    }

    /**
     * EB-002：统一索引越界 → IllegalArgumentException。
     */
    @Test
    void eb002_tooLargeUnifiedIndexThrowsIllegalArgument() {
        FieldAccessors accessors = FieldAccessors.of(AllTypesFieldTestEntity.class);
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.set(999999, entity, "x"));
        assertTrue(ex.getMessage().contains("999999"),
                "异常消息应包含索引值 999999，实际：" + ex.getMessage());
    }

    /**
     * EB-003：特化 API 的非法索引同样抛 IllegalArgumentException。
     * <p>
     * 聚合层的特化入口（setInt / getLong / setBoolean 等）与通用入口共用同一个 checkIndex，
     * 必须保证特化入口不绕过校验。
     */
    @Test
    void eb003_specializedApisAlsoRejectIllegalUnifiedIndex() {
        FieldAccessors accessors = FieldAccessors.of(AllTypesFieldTestEntity.class);
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        assertThrows(IllegalArgumentException.class,
                () -> accessors.getInt(-1, entity));

        assertThrows(IllegalArgumentException.class,
                () -> accessors.setLong(9999, entity, 0L));

        assertThrows(IllegalArgumentException.class,
                () -> accessors.getBoolean(-99, entity));
    }

    // ==================== EB-004：查询 null ====================

    /**
     * EB-004：getFieldGetterIndex / getFieldSetterIndex 传 null 字段名返回 -1。
     * <p>
     * 内部循环条件是 {@code fieldNames[i].equals(fieldName)}，fieldName 为 null 时
     * {@link String#equals(Object)} 对 null 返回 false（Java 规范），不抛 NPE，
     * 循环结束后自然走到返回 -1。
     */
    @Test
    void eb004_nullFieldNameQueryReturnsMinusOne() {
        FieldAccessors accessors = FieldAccessors.of(AllTypesFieldTestEntity.class);
        assertEquals(-1, accessors.getFieldGetterIndex((String) null),
                "null 字段名查询应返回 -1（equals(null) 返回 false）");
        assertEquals(-1, accessors.getFieldSetterIndex((String) null),
                "null 字段名查询应返回 -1");
    }

    // ==================== EB-005 ~ EB-006：of() 类级参数 ====================

    /**
     * EB-005：of(null) 抛 NPE。
     */
    @Test
    void eb005_ofNullClassThrowsNpe() {
        assertThrows(NullPointerException.class, () -> FieldAccessors.of(null));
    }

    /**
     * EB-006：of(int.class) / of(String[].class) 抛 IllegalArgumentException。
     * <p>
     * primitive / 数组类型不支持，解析阶段拦截。
     */
    @Test
    void eb006_ofPrimitiveOrArrayClassThrowsIllegalArgument() {
        assertThrows(IllegalArgumentException.class,
                () -> FieldAccessors.of(int.class),
                "primitive 类型应被拒绝");
        assertThrows(IllegalArgumentException.class,
                () -> FieldAccessors.of(String[].class),
                "数组类型应被拒绝");
    }

    // ==================== EB-008：策略阈值两侧 ====================

    /**
     * EB-008：字段数恰好 500 / 501 时的策略选择与读写等价性。
     * <p>
     * 夹具由动态工厂按数量生成，不新增静态实体文件；两侧均需验证聚合层可用且首末字段可读写。
     */
    @Test
    void eb008_thresholdBoundaryFieldsSelectStrategyCorrectly() throws Exception {
        final Class<?> atThreshold = DynamicFieldFixtureFactory.fieldEntity(500);
        final Class<?> overThreshold = DynamicFieldFixtureFactory.fieldEntity(501);

        // 阈值上界走字节码，越界一个字段即回退 VarHandle
        assertNotNull(FieldByteCodeInvoker.of(atThreshold), "500 字段应生成字节码调用器");
        assertNull(FieldByteCodeInvoker.of(overThreshold), "501 字段应回退到 VarHandle");

        final FieldAccessors atAccessors = FieldAccessors.of(atThreshold);
        final FieldAccessors overAccessors = FieldAccessors.of(overThreshold);
        assertNotNull(atAccessors, "阈值上界聚合层应可用");
        assertNotNull(overAccessors, "阈值下界聚合层应可用");

        verifyFirstAndLastField(atAccessors, atThreshold, 500);
        verifyFirstAndLastField(overAccessors, overThreshold, 501);
    }

    /**
     * 对动态夹具的首字段与末字段各写一次再读回，确认统一索引覆盖完整字段区间。
     */
    private static void verifyFirstAndLastField(FieldAccessors accessors, Class<?> entityClass,
                                                int fieldCount) throws Exception {
        final Object entity = entityClass.getDeclaredConstructor().newInstance();
        final int firstIndex = accessors.getFieldGetterIndex("field0");
        final int lastIndex = accessors.getFieldGetterIndex("field" + (fieldCount - 1));
        assertTrue(firstIndex >= 0 && lastIndex >= 0, "首末字段都应进入统一索引");

        accessors.setInt(firstIndex, entity, 11);
        accessors.setInt(lastIndex, entity, 22);
        assertEquals(11, accessors.getInt(firstIndex, entity), "首字段读回值应与写入值一致");
        assertEquals(22, accessors.getInt(lastIndex, entity), "末字段读回值应与写入值一致");
    }
}
