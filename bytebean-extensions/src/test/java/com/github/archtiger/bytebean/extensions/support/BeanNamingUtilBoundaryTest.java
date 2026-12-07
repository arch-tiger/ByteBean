package com.github.archtiger.bytebean.extensions.support;

import com.github.archtiger.bytebean.extensions.fixtures.entity.EmptyEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.NamingBoundaryEntity;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BeanNamingUtil 极端边界测试（EB-001 ~ EB-006）。
 * <p>
 * 用例定义见 docs/extensions/测试用例/BeanNamingUtil测试用例.md。
 */
class BeanNamingUtilBoundaryTest {

    /** EB-001 */
    @Test
    void views_withNullClass_shouldThrowNpe() {
        final NullPointerException getterException =
                assertThrows(NullPointerException.class, () -> BeanNamingUtil.getterMap(null));
        assertTrue(getterException.getMessage().contains("beanClass must not be null"));
        assertThrows(NullPointerException.class, () -> BeanNamingUtil.setterMap(null));
        assertThrows(NullPointerException.class, () -> BeanNamingUtil.noArgAccessorMap(null));
    }

    /** EB-002 */
    @Test
    void views_withMethodlessClass_shouldReturnEmptyMaps() {
        assertTrue(BeanNamingUtil.getterMap(EmptyEntity.class).isEmpty());
        assertTrue(BeanNamingUtil.setterMap(EmptyEntity.class).isEmpty());
        // 空类只剩 Object 声明方法，无参视图同样为空。
        assertTrue(BeanNamingUtil.noArgAccessorMap(EmptyEntity.class).isEmpty());
    }

    /** EB-003 */
    @Test
    void views_shouldSkipNonPublicAndStaticAccessors() {
        final Map<String, ?> getters = BeanNamingUtil.getterMap(NamingBoundaryEntity.class);

        assertFalse(getters.containsKey("getProtected"));
        assertFalse(getters.containsKey("getPackagePrivate"));
        assertFalse(getters.containsKey("getPrivate"));
        assertFalse(getters.containsKey("getStatic"));
        assertFalse(BeanNamingUtil.setterMap(NamingBoundaryEntity.class).containsKey("setStatic"));
    }

    /** EB-004 */
    @Test
    void fieldNameConversion_withShortestLegalName() {
        assertEquals("x", BeanNamingUtil.fieldNameOfGetter("isX"));
        assertEquals("x", BeanNamingUtil.fieldNameOfSetter("setX"));
    }

    /** EB-005 */
    @Test
    void getterCandidateNames_withEmptyFieldName_shouldOnlyConcatPrefix() {
        assertEquals("get", BeanNamingUtil.getterNameOf(""));
        assertEquals("is", BeanNamingUtil.isGetterNameOf(""));
    }

    /** EB-006 */
    @Test
    void nameConversion_withNullInput_shouldThrowNpe() {
        assertThrows(NullPointerException.class, () -> BeanNamingUtil.fieldNameOfSetter(null));
        assertThrows(NullPointerException.class, () -> BeanNamingUtil.fieldNameOfGetter(null));
        assertThrows(NullPointerException.class, () -> BeanNamingUtil.isGetterNameOf(null));
        assertThrows(NullPointerException.class, () -> BeanNamingUtil.getterNameOf(null));
    }
}
