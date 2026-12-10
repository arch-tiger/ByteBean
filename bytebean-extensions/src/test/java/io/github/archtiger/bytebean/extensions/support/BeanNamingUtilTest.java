package io.github.archtiger.bytebean.extensions.support;

import io.github.archtiger.bytebean.extensions.fixtures.entity.ExtendedNameEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.NamingBoundaryEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.OverloadedGetterSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.OverloadedSetterTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SourceRecordEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SyntheticBridgeNamingEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BeanNamingUtil 完整功能测试（FT-001 ~ FT-012）。
 * <p>
 * 用例定义见 docs/extensions/测试用例/BeanNamingUtil测试用例.md。
 */
class BeanNamingUtilTest {

    /** FT-001 */
    @Test
    void getterMap_shouldCollectOnlySpecConformingGetters() {
        final Map<String, Method> getters = BeanNamingUtil.getterMap(NamingBoundaryEntity.class);

        assertEquals(Set.of("getX", "isY", "isW"), getters.keySet());
    }

    /** FT-002 */
    @Test
    void setterMap_shouldCollectOnlySingleArgSetXxx() {
        final Map<String, Method> setters = BeanNamingUtil.setterMap(NamingBoundaryEntity.class);

        assertEquals(Set.of("setX", "setA"), setters.keySet());
    }

    /** FT-003 */
    @Test
    void noArgAccessorMap_shouldIgnoreNamePrefixButRequireNoArg() {
        final Map<String, Method> accessors = BeanNamingUtil.noArgAccessorMap(NamingBoundaryEntity.class);

        assertTrue(accessors.keySet().containsAll(
                Set.of("getX", "get", "isY", "isZ", "isW", "is", "set", "setB")));
        assertFalse(accessors.containsKey("getName"));
        assertFalse(accessors.containsKey("setA"));
        assertFalse(accessors.containsKey("setC"));
    }

    /** FT-004 */
    @Test
    void views_shouldIncludeInheritedAccessors() {
        final Map<String, Method> getters = BeanNamingUtil.getterMap(ExtendedNameEntity.class);
        final Map<String, Method> setters = BeanNamingUtil.setterMap(ExtendedNameEntity.class);

        assertTrue(getters.containsKey("getId"));
        assertTrue(setters.containsKey("setId"));
        assertEquals(String.class, setters.get("setData").getParameterTypes()[0]);
    }

    /** FT-005 */
    @Test
    void getterMap_shouldKeepSubclassDeclarationOnCovariantOverride() {
        final Map<String, Method> getters = BeanNamingUtil.getterMap(ExtendedNameEntity.class);

        assertTrue(Arrays.stream(ExtendedNameEntity.class.getDeclaredMethods())
                .anyMatch(method -> method.getName().equals("getData") && method.isBridge()));
        assertEquals(String.class, getters.get("getData").getReturnType());
        assertFalse(getters.get("getData").isBridge());
    }

    /** FT-006 */
    @Test
    void views_shouldKeepFirstDeclarationOnSameNameOverload() {
        final Map<String, Method> getters = BeanNamingUtil.getterMap(OverloadedGetterSourceEntity.class);
        final Map<String, Method> setters = BeanNamingUtil.setterMap(OverloadedSetterTargetEntity.class);

        assertEquals(0, getters.get("getAge").getParameterCount());
        assertEquals(1, setters.get("setName").getParameterCount());
    }

    /** FT-007 */
    @Test
    void views_shouldExcludeObjectDeclaredMethods() {
        final Map<String, Method> getters = BeanNamingUtil.getterMap(NamingBoundaryEntity.class);
        final Map<String, Method> setters = BeanNamingUtil.setterMap(NamingBoundaryEntity.class);
        final Map<String, Method> accessors = BeanNamingUtil.noArgAccessorMap(NamingBoundaryEntity.class);

        for (String objectMethodName : Set.of("toString", "hashCode", "equals", "getClass")) {
            assertFalse(getters.containsKey(objectMethodName));
            assertFalse(setters.containsKey(objectMethodName));
            assertFalse(accessors.containsKey(objectMethodName));
        }
    }

    /** FT-008 */
    @Test
    void recordViews_shouldExposeComponentAccessorsWithoutBeanPrefix() {
        final Map<String, Method> accessors = BeanNamingUtil.noArgAccessorMap(SourceRecordEntity.class);

        assertEquals(String.class, accessors.get("name").getReturnType());
        assertEquals(Integer.class, accessors.get("age").getReturnType());
        assertEquals(Boolean.class, accessors.get("enabled").getReturnType());
        assertEquals(String.class, accessors.get("extra").getReturnType());
        assertTrue(BeanNamingUtil.getterMap(SourceRecordEntity.class).isEmpty());
    }

    /** FT-009 */
    @Test
    void fieldNameConversion_shouldOnlyLowerFirstChar() {
        assertEquals("name", BeanNamingUtil.fieldNameOfSetter("setName"));
        assertEquals("name", BeanNamingUtil.fieldNameOfGetter("getName"));
        assertEquals("active", BeanNamingUtil.fieldNameOfGetter("isActive"));
        assertEquals("uRL", BeanNamingUtil.fieldNameOfSetter("setURL"));
        assertEquals("uRL", BeanNamingUtil.fieldNameOfGetter("getURL"));
    }

    /** FT-010 */
    @Test
    void getterCandidateNames_shouldBuildBothPrefixes() {
        assertEquals("isEnabled", BeanNamingUtil.isGetterNameOf("enabled"));
        assertEquals("getEnabled", BeanNamingUtil.getterNameOf("enabled"));
        assertEquals("getAge", BeanNamingUtil.getterNameOf("age"));
        assertEquals("isActive", BeanNamingUtil.isGetterNameOf("active"));
    }

    /** FT-011 */
    @Test
    void predicates_shouldFollowNameLengthAndReturnTypeRules() throws NoSuchMethodException {
        assertFalse(BeanNamingUtil.isGetterWithGet(NamingBoundaryEntity.class.getMethod("get")));
        assertTrue(BeanNamingUtil.isGetterWithGet(NamingBoundaryEntity.class.getMethod("getX")));
        assertFalse(BeanNamingUtil.isGetterWithIs(NamingBoundaryEntity.class.getMethod("is")));
        assertTrue(BeanNamingUtil.isGetterWithIs(NamingBoundaryEntity.class.getMethod("isY")));
        assertFalse(BeanNamingUtil.isGetterWithIs(NamingBoundaryEntity.class.getMethod("isZ")));
        assertTrue(BeanNamingUtil.isGetterWithIs(NamingBoundaryEntity.class.getMethod("isW")));
        assertFalse(BeanNamingUtil.isSetter(NamingBoundaryEntity.class.getMethod("set")));
        assertTrue(BeanNamingUtil.isSetter(NamingBoundaryEntity.class.getMethod("setA", String.class)));
    }

    /** FT-012 */
    @Test
    void getterMap_shouldNotFilterSyntheticOrBridgeEntries() {
        final Map<String, Method> getters =
                BeanNamingUtil.getterMap(SyntheticBridgeNamingEntity.entityType());

        final Method synthetic = getters.get("synthetic");
        assertNotNull(synthetic);
        assertTrue(synthetic.isSynthetic());
        assertEquals(String.class, synthetic.getReturnType());

        final Method bridge = getters.get("bridge");
        assertNotNull(bridge);
        assertTrue(bridge.isBridge());
        assertTrue(bridge.isSynthetic());
        assertEquals(String.class, bridge.getReturnType());
    }
}
