package io.github.archtiger.bytebean.extensions.copier.internal;

import io.github.archtiger.bytebean.extensions.fixtures.entity.EmptyEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.NonPublicNamingEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SourceRecordEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BeanNamingUtil 极端边界测试（EB-001 ~ EB-007）。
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
        assertTrue(BeanNamingUtil.noArgAccessorMap(EmptyEntity.class).isEmpty());
    }

    /** EB-003 */
    @Test
    void views_shouldSkipNonPublicAndStaticAccessors() {
        final Map<String, Method> getters = BeanNamingUtil.getterMap(NonPublicNamingEntity.class);
        final Map<String, Method> setters = BeanNamingUtil.setterMap(NonPublicNamingEntity.class);
        final Map<String, Method> accessors = BeanNamingUtil.noArgAccessorMap(NonPublicNamingEntity.class);

        for (String name : new String[]{"getProtected", "getPackagePrivate", "getPrivate", "getStatic"}) {
            assertFalse(getters.containsKey(name));
        }
        for (String name : new String[]{"setProtected", "setPackagePrivate", "setPrivate", "setStatic"}) {
            assertFalse(setters.containsKey(name));
        }
        assertFalse(accessors.containsKey("getStatic"));
        assertFalse(accessors.containsKey("staticAccessor"));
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

    /** EB-007 */
    @Test
    void views_shouldExcludeRecordDeclaredMethods() {
        assertNoRecordDeclaredMethod(BeanNamingUtil.getterMap(SourceRecordEntity.class));
        assertNoRecordDeclaredMethod(BeanNamingUtil.setterMap(SourceRecordEntity.class));
        assertNoRecordDeclaredMethod(BeanNamingUtil.noArgAccessorMap(SourceRecordEntity.class));
    }

    private static void assertNoRecordDeclaredMethod(Map<String, Method> view) {
        for (Method method : view.values()) {
            assertFalse(method.getDeclaringClass() == Record.class,
                    "Record 声明方法不应进入视图: " + method.getName());
        }
    }
}
