package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FieldAccessors} 聚合层极端边界测试（EB-001 ~ EB-007）。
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
}
