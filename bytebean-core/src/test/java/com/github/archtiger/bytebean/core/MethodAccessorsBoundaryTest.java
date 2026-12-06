package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.method.TestMethodEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link MethodAccessors} 聚合层极端边界测试（EB-001 ~ EB-006）。
 * <p>
 * 依据 {@code ../../../../docs/core/测试用例/MethodAccessors测试用例.md}，本文件承载聚合层边界行为：
 * 非法统一索引、查询 null / 参数数组 null、类级参数快速失败。
 */
class MethodAccessorsBoundaryTest {

    // ==================== EB-001 ~ EB-002：统一索引非法 ====================

    /**
     * EB-001：统一索引负数 → IllegalArgumentException。
     */
    @Test
    void eb001_negativeUnifiedIndexThrowsIllegalArgument() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class)).value();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.invoke(-1, new TestMethodEntity()));
        assertTrue(ex.getMessage().contains("-1"),
                "异常消息应包含索引值 -1，实际：" + ex.getMessage());
    }

    /**
     * EB-002：统一索引越界 → IllegalArgumentException。
     */
    @Test
    void eb002_tooLargeUnifiedIndexThrowsIllegalArgument() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class)).value();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.invoke(9999, new TestMethodEntity()));
        assertTrue(ex.getMessage().contains("9999"),
                "异常消息应包含索引值 9999，实际：" + ex.getMessage());
    }

    // ==================== EB-003 ~ EB-004：查询边界 ====================

    /**
     * EB-003：getMethodIndex(String, Class...) 参数类型数组 null 返回 -1。
     * <p>
     * {@code Arrays.equals(null, ...)} 永远返回 false，不抛 NPE。
     */
    @Test
    void eb003_nullParamTypeArrayReturnsMinusOne() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class)).value();
        assertEquals(-1, accessors.getMethodIndex("getInt", (Class<?>[]) null));
    }

    /**
     * EB-004：getMethodIndex(String) null / 空字符串返回 -1。
     */
    @Test
    void eb004_nullOrEmptyMethodNameReturnsMinusOne() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class)).value();
        assertEquals(-1, accessors.getMethodIndex((String) null));
        assertEquals(-1, accessors.getMethodIndex(""));
    }

    // ==================== EB-005：of() 类级参数 ====================

    /**
     * EB-005：of(null) / of(int.class) / of(String[].class) 抛异常。
     */
    @Test
    void eb005_ofNullPrimitiveOrArrayClassThrowsException() {
        assertThrows(NullPointerException.class, () -> MethodAccessors.of(null));
        assertThrows(IllegalArgumentException.class,
                () -> MethodAccessors.of(int.class),
                "primitive 类型应被拒绝");
        assertThrows(IllegalArgumentException.class,
                () -> MethodAccessors.of(String[].class),
                "数组类型应被拒绝");
    }

    // ==================== EB-006：getMethodIndex(Method) null ====================

    /**
     * EB-006：getMethodIndex(Method) 传 null 抛 NPE。
     */
    @Test
    void eb006_nullReflectMethodThrowsNpe() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class)).value();
        assertThrows(NullPointerException.class,
                () -> accessors.getMethodIndex((Method) null));
    }
}
