package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import com.github.archtiger.bytebean.core.fixtures.constructor.TestConstructorEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ConstructorAccessors} 聚合层极端边界测试（EB-001 ~ EB-007）。
 * <p>
 * 依据 {@code ../../../../docs/core/测试用例/ConstructorAccessors测试用例.md}，本文件承载聚合层边界行为：
 * 非法统一索引、查询参数 null、primitive/包装不匹配、空参数数组、类级参数快速失败。
 */
class ConstructorAccessorsBoundaryTest {

    // ==================== EB-001 ~ EB-002：统一索引非法 ====================

    /**
     * EB-001：统一索引负数 → IllegalArgumentException。
     */
    @Test
    void eb001_negativeUnifiedIndexThrowsIllegalArgument() {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.newInstance(-1));
        assertTrue(ex.getMessage().contains("-1"),
                "异常消息应包含索引值 -1，实际：" + ex.getMessage());
    }

    /**
     * EB-002：统一索引越界 → IllegalArgumentException。
     */
    @Test
    void eb002_tooLargeUnifiedIndexThrowsIllegalArgument() {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.newInstance(9999, new Object[0]));
        assertTrue(ex.getMessage().contains("9999"),
                "异常消息应包含索引值 9999，实际：" + ex.getMessage());
    }

    // ==================== EB-003 ~ EB-005：查询边界 ====================

    /**
     * EB-003：getConstructorIndex(Class...) null 参数类型数组返回 -1。
     */
    @Test
    void eb003_nullParamTypesArrayReturnsMinusOne() {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);

        int index = assertDoesNotThrow(() -> accessors.getConstructorIndex((Class<?>[]) null),
                "null 参数数组不得抛 NPE");
        assertEquals(-1, index, "null 数组与任何真实参数列表都不相等，应返回 -1");
    }

    /**
     * EB-004：getConstructorIndex(Constructor) 传 null 抛 NPE。
     */
    @Test
    void eb004_nullConstructorThrowsNpe() {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);
        assertThrows(NullPointerException.class,
                () -> accessors.getConstructorIndex((Constructor<?>) null),
                "Constructor 入参为 null 时应抛 NPE");
    }

    /**
     * EB-005：空参数类型数组等价于无参构造器查询。
     */
    @Test
    void eb005_emptyParamTypesArrayMatchesNoArgsConstructor() {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);
        assertEquals(0, accessors.getConstructorIndex(new Class<?>[0]),
                "空参数数组应等价于无参构造器查询（索引 0）");
    }

    // ==================== EB-006：primitive / 包装不匹配 ====================

    /**
     * EB-006：primitive 与包装类型查询不互相匹配。
     * <p>
     * Arrays.equals 精确匹配下，{@code int.class} 与 {@code Integer.class} 视为不同类型、
     * 各占独立索引。夹具 B（ConstructorVisibilityEntity）不含 {@code (Integer)} 构造器，
     * 用它验证 {@code Integer.class} 查询返回 -1。
     */
    @Test
    void eb006_primitiveAndWrapperNotEquivalent() {
        // 夹具 A 同时声明 (int) 和 (Integer)，两者索引不同
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);
        int intIdx = accessors.getConstructorIndex(int.class);
        int integerIdx = accessors.getConstructorIndex(Integer.class);
        assertNotEquals(intIdx, integerIdx, "int 与 Integer 索引不得相同");
        assertTrue(intIdx >= 0 && integerIdx >= 0);

        // 夹具 B 无 (Integer) 构造器 → Integer.class 查询返回 -1
        ConstructorAccessors visibilityAccessors = ConstructorAccessors.of(ConstructorVisibilityEntity.class);
        assertEquals(-1, visibilityAccessors.getConstructorIndex(Integer.class),
                "不含 (Integer) 构造器的类上 Integer.class 查询应返回 -1");
    }

    // ==================== EB-007：of() 类级参数快速失败 ====================

    /**
     * EB-007：of(null) / of(int.class) / of(String[].class) 抛异常。
     */
    @Test
    void eb007_ofNullPrimitiveAndArrayTypeRejected() {
        assertThrows(NullPointerException.class, () -> ConstructorAccessors.of(null));

        assertThrows(IllegalArgumentException.class, () -> ConstructorAccessors.of(int.class),
                "primitive 类型应抛 IllegalArgumentException");
        assertThrows(IllegalArgumentException.class, () -> ConstructorAccessors.of(String[].class),
                "数组类型应抛 IllegalArgumentException");
    }
}
