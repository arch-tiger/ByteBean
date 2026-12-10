package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.TestConstructorEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ConstructorAccessors} 极端边界测试（EB-001 ~ EB-007）。
 * <p>
 * 用例依据 {@code docs/core/测试用例/ConstructorAccessors测试用例.md}，覆盖非法索引、
 * 查询参数边界、类型匹配边界与不支持的目标类型。
 */
class ConstructorAccessorsBoundaryTest {

    /**
     * EB-001：统一索引为负数时抛 IllegalArgumentException。
     */
    @Test
    void eb001_negativeUnifiedIndexThrowsIllegalArgument() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.newInstance(-1));
        assertTrue(ex.getMessage().contains("Invalid constructor index: -1"));
    }

    /**
     * EB-002：统一索引越界时抛 IllegalArgumentException。
     */
    @Test
    void eb002_tooLargeUnifiedIndexThrowsIllegalArgument() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.newInstance(9999));
        assertTrue(ex.getMessage().contains("Invalid constructor index: 9999"));
    }

    /**
     * EB-003：getConstructorIndexByParamTypes(Class...) 参数类型数组为 null 时抛 NullPointerException。
     */
    @Test
    void eb003_nullParamTypesArrayThrowsNpe() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.getConstructorIndexByParamTypes((Class<?>[]) null));
    }

    /**
     * EB-004：getConstructorIndexByConstructor(Constructor) 传 null 抛 NullPointerException。
     */
    @Test
    void eb004_nullConstructorThrowsNpe() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.getConstructorIndexByConstructor((Constructor<?>) null));
    }

    /**
     * EB-005：of(null) / of(int.class) / of(String[].class) 按约定抛异常。
     */
    @Test
    void eb005_ofNullPrimitiveOrArrayClassThrowsException() {
        assertThrows(NullPointerException.class, () -> ConstructorAccessors.of(null));
        assertThrows(IllegalArgumentException.class, () -> ConstructorAccessors.of(int.class));
        assertThrows(IllegalArgumentException.class, () -> ConstructorAccessors.of(String[].class));
    }

    /**
     * EB-006：primitive 与包装类型查询不互相匹配。
     */
    @Test
    void eb006_primitiveAndWrapperTypesDoNotMatch() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(ConstructorVisibilityEntity.class).value());
        assertTrue(accessors.getConstructorIndexByParamTypes(int.class) >= 0);
        assertEquals(-1, accessors.getConstructorIndexByParamTypes(Integer.class));
    }

    /**
     * EB-007：空参数类型数组等价于无参构造器查询。
     */
    @Test
    void eb007_emptyParamTypesArrayMatchesNoArgsConstructor() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());
        assertEquals(0, accessors.getConstructorIndexByParamTypes(new Class<?>[0]));
    }
}
