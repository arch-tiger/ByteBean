package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.method.TestMethodEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MethodAccessors} 极端边界测试（EB-001 ~ EB-007）。
 * <p>
 * 用例依据 {@code docs/core/测试用例/MethodAccessors测试用例.md}，覆盖非法索引、
 * 空查询条件、空实例与空取值，以及不支持的目标类型。
 */
class MethodAccessorsBoundaryTest {

    /**
     * EB-001：统一索引为负数时抛 IllegalArgumentException。
     */
    @Test
    void eb001_negativeUnifiedIndexThrowsIllegalArgument() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.invoke(-1, new TestMethodEntity()));
        assertTrue(ex.getMessage().contains("Invalid method index: -1"));
    }

    /**
     * EB-002：统一索引越界时抛 IllegalArgumentException。
     */
    @Test
    void eb002_tooLargeUnifiedIndexThrowsIllegalArgument() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.invoke(9999, new TestMethodEntity()));
        assertTrue(ex.getMessage().contains("Invalid method index: 9999"));
    }

    /**
     * EB-003：参数类型数组为 null 时抛 NullPointerException。
     */
    @Test
    void eb003_nullParamTypeArrayThrowsNpe() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.getMethodIndexByNameAndParamTypes("getValue", (Class<?>[]) null));
    }

    /**
     * EB-004：方法名为 null 抛 NPE，空字符串返回 -1。
     */
    @Test
    void eb004_nullMethodNameThrowsNpeEmptyNameReturnsMinusOne() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.getMethodIndexByNameAndParamTypes((String) null));
        assertEquals(-1, accessors.getMethodIndexByNameAndParamTypes(""));
    }

    /**
     * EB-005：of(null) / of(int.class) / of(String[].class) 按约定抛异常。
     */
    @Test
    void eb005_ofNullPrimitiveOrArrayClassThrowsException() {
        assertThrows(NullPointerException.class, () -> MethodAccessors.of(null));
        assertThrows(IllegalArgumentException.class, () -> MethodAccessors.of(int.class));
        assertThrows(IllegalArgumentException.class, () -> MethodAccessors.of(String[].class));
    }

    /**
     * EB-006：getMethodIndexByMethod(Method) 传 null 抛 NullPointerException。
     */
    @Test
    void eb006_nullReflectMethodThrowsNpe() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.getMethodIndexByMethod((Method) null));
    }

    /**
     * EB-007：空实例被拒绝，空取值按目标方法语义处理后仍可正常调用。
     */
    @Test
    void eb007_nullInstanceAndNullArgumentHandling() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());
        int noArgIndex = accessors.getMethodIndexByNameAndParamTypes("voidMethod");
        assertThrows(NullPointerException.class, () -> accessors.invoke(noArgIndex, null));

        TestMethodEntity entity = new TestMethodEntity();
        int setStringIndex = accessors.getMethodIndexByNameAndParamTypes("setString", String.class);
        assertDoesNotThrow(() -> accessors.invoke(setStringIndex, entity, (Object) null));
        int getStringIndex = accessors.getMethodIndexByNameAndParamTypes("getString");
        assertNull(accessors.invoke(getStringIndex, entity));

        accessors.invoke(setStringIndex, entity, "ok");
        assertEquals("ok", accessors.invoke(getStringIndex, entity));
    }
}
