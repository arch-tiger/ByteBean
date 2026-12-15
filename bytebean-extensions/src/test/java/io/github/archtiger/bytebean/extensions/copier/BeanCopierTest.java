package io.github.archtiger.bytebean.extensions.copier;

import io.github.archtiger.bytebean.extensions.fixtures.entity.AllPrimitiveTypesEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.BooleanBeanSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.BooleanBeanTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.ComplexTypeSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.ComplexTypeTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.ExtendedNameEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.GetOnlyBooleanSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.IdNameTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.IntValueSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.JdkChildArrayListSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.JdkChildArrayListTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.JdkChildHashMapSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.JdkChildHashMapTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.MismatchRecordTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.MismatchValueSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.MismatchValueTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.NoSetterTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.PrimitiveSetterTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.PublicArgsOnlyBeanEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.RecordTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SourceBeanEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SourceRecordEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SyntheticGetterSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SyntheticTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.TargetBeanEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.WrapperIsGetterSourceEntity;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BeanCopier 完整功能测试（FT-001 ~ FT-041）。
 * <p>
 * 用例定义见 docs/extensions/测试用例/BeanCopier测试用例.md。
 */
class BeanCopierTest {

    private static final String NON_PUBLIC_RECORD_CLASS =
            "io.github.archtiger.bytebean.extensions.fixtures.entity.NonPublicCanonicalRecordTargetEntity";

    /** FT-001 */
    @Test
    void beanToBean_shouldCopyOnlyMatchedNonNullFields() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        origin.setAge(null);
        origin.setEnabled(true);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");
        target.setAge(18);
        target.setEnabled(false);
        target.setNote("keep");

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(18, copied.getAge());
        assertTrue(copied.getEnabled());
        assertEquals("keep", copied.getNote());
    }

    /** FT-002 */
    @Test
    void beanToBean_shouldKeepTargetValuesWhenAllSourceFieldsNull() {
        final SourceBeanEntity origin = new SourceBeanEntity();

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("keep-name");
        target.setAge(20);
        target.setEnabled(true);
        target.setNote("keep-note");

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("keep-name", copied.getName());
        assertEquals(20, copied.getAge());
        assertTrue(copied.getEnabled());
        assertEquals("keep-note", copied.getNote());
    }

    /** FT-003 */
    @Test
    void beanToBean_shouldPairBooleanPrimitiveWithIsGetter() {
        final BooleanBeanSourceEntity origin = new BooleanBeanSourceEntity();
        origin.setName("alice");
        origin.setEnabled(true);
        origin.setActive(false);

        final BooleanBeanTargetEntity target = new BooleanBeanTargetEntity();
        target.setName("old");
        target.setEnabled(false);
        target.setActive(true);

        final BooleanBeanTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertTrue(copied.isEnabled());
        assertFalse(copied.isActive());
    }

    /** FT-004 */
    @Test
    void beanToBean_shouldSkipTypeMismatchFields() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("100");

        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final MismatchValueTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(50, copied.getValue());
    }

    /** FT-005 */
    @Test
    void beanToBean_shouldShallowCopyReferenceFields() {
        final List<String> tags = new ArrayList<>(List.of("tag1", "tag2"));
        final Map<String, String> metadata = new HashMap<>(Map.of("k", "v"));
        final ComplexTypeSourceEntity origin = new ComplexTypeSourceEntity();
        origin.setName("alice");
        origin.setTags(tags);
        origin.setMetadata(metadata);

        final ComplexTypeTargetEntity target = new ComplexTypeTargetEntity();
        target.setName("old");
        target.setTags(List.of("old-tag"));
        target.setMetadata(Map.of("old-key", "old-value"));

        final ComplexTypeTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertSame(tags, copied.getTags());
        assertSame(metadata, copied.getMetadata());

        tags.add("tag3");
        metadata.put("k2", "v2");
        assertEquals(List.of("tag1", "tag2", "tag3"), copied.getTags());
        assertEquals("v2", copied.getMetadata().get("k2"));
    }

    /** FT-006 */
    @Test
    void beanToBean_shouldPairInheritedAccessors() {
        final ExtendedNameEntity origin = new ExtendedNameEntity();
        origin.setId(7);
        origin.setName("child-name");

        final IdNameTargetEntity target = new IdNameTargetEntity();
        target.setId(0);
        target.setName("old");

        final IdNameTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals(7, copied.getId());
        assertEquals("child-name", copied.getName());
    }

    /** FT-007 */
    @Test
    void recordToBean_shouldCopyOnlyMatchedNonNullFields() {
        final SourceRecordEntity origin = new SourceRecordEntity("bob", null, true, "ignored");

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");
        target.setAge(20);
        target.setEnabled(false);
        target.setNote("keep");

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("bob", copied.getName());
        assertEquals(20, copied.getAge());
        assertTrue(copied.getEnabled());
        assertEquals("keep", copied.getNote());
    }

    /** FT-008 */
    @Test
    void recordToBean_shouldIgnoreComponentsWithoutTargetSetter() {
        final SourceRecordEntity origin = new SourceRecordEntity("bob", 30, true, "ignored");

        final NoSetterTargetEntity target = new NoSetterTargetEntity();

        final NoSetterTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("keep", copied.getTitle());
    }

    /** FT-009 */
    @Test
    void beanToRecord_shouldRebuildNewInstanceWithNullForMissingComponents() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("new");
        origin.setAge(25);
        origin.setEnabled(true);

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class);

        assertNotNull(copied);
        assertEquals("new", copied.name());
        assertEquals(25, copied.age());
        assertNull(copied.city());
        assertEquals("new", origin.getName());
    }

    /** FT-010 */
    @Test
    void beanToRecord_shouldFillNullWhenSourceValuesAllNull() {
        final SourceBeanEntity origin = new SourceBeanEntity();

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class);

        assertNull(copied.name());
        assertNull(copied.age());
        assertNull(copied.city());
    }

    /** FT-011 */
    @Test
    void beanToRecord_shouldFillNullForTypeMismatchComponent() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("100");

        final MismatchRecordTargetEntity copied = BeanCopier.copy(origin, MismatchRecordTargetEntity.class);

        assertEquals("alice", copied.name());
        assertNull(copied.value());
    }

    /** FT-012 */
    @Test
    void recordToRecord_shouldRebuildNewInstance() {
        final SourceRecordEntity origin = new SourceRecordEntity("alice", 25, true, "x");

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class);

        assertNotNull(copied);
        assertNotSame(origin, copied);
        assertEquals("alice", copied.name());
        assertEquals(25, copied.age());
        assertNull(copied.city());
    }

    /** FT-013 */
    @Test
    void repeatedCopiesOfSameTypePair_shouldBehaveConsistently() {
        for (int round = 0; round < 3; round++) {
            final SourceBeanEntity origin = new SourceBeanEntity();
            origin.setName("round-" + round);
            origin.setEnabled(true);

            final TargetBeanEntity target = new TargetBeanEntity();
            target.setName("old");
            target.setAge(18);

            final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

            assertSame(target, copied);
            assertEquals("round-" + round, copied.getName());
            assertEquals(18, copied.getAge());
            assertTrue(copied.getEnabled());
        }
    }

    /** FT-014 */
    @Test
    void copyToBeanClass_withBeanOrigin_shouldCreateNewFilledInstance() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        origin.setAge(null);
        origin.setEnabled(true);

        final TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class);

        assertNotNull(copied);
        assertEquals("alice", copied.getName());
        assertNull(copied.getAge());
        assertTrue(copied.getEnabled());
        assertNull(copied.getNote());
        assertEquals("alice", origin.getName());
    }

    /** FT-015 */
    @Test
    void copyToBeanClass_withRecordOrigin_shouldCreateNewFilledInstance() {
        final SourceRecordEntity origin = new SourceRecordEntity("bob", null, true, "ignored");

        final TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class);

        assertNotNull(copied);
        assertEquals("bob", copied.getName());
        assertNull(copied.getAge());
        assertTrue(copied.getEnabled());
        assertNull(copied.getNote());
    }

    /** FT-016 */
    @Test
    void repeatedRecordRebuildsOfSameTypePair_shouldReturnDistinctInstances() {
        final RecordTargetEntity first = BeanCopier.copy(
                new SourceRecordEntity("alice", 25, true, "x"), RecordTargetEntity.class);
        final RecordTargetEntity second = BeanCopier.copy(
                new SourceRecordEntity("alice", 25, true, "x"), RecordTargetEntity.class);

        assertNotNull(first);
        assertNotNull(second);
        assertNotSame(first, second);
        assertEquals("alice", first.name());
        assertEquals(25, first.age());
        assertNull(first.city());
        assertEquals("alice", second.name());
        assertEquals(25, second.age());
        assertNull(second.city());
    }

    /** FT-017 */
    @Test
    void differentOriginTypes_shouldNotSharePairingPlan() {
        final SourceBeanEntity beanOrigin = new SourceBeanEntity();
        beanOrigin.setName("bean");

        final TargetBeanEntity beanTarget = new TargetBeanEntity();
        BeanCopier.copyInto(beanOrigin, beanTarget);

        final SourceRecordEntity recordOrigin = new SourceRecordEntity("record", 20, true, "extra");
        final TargetBeanEntity recordTarget = new TargetBeanEntity();
        BeanCopier.copyInto(recordOrigin, recordTarget);

        assertEquals("bean", beanTarget.getName());
        assertNull(beanTarget.getAge());
        assertEquals("record", recordTarget.getName());
        assertEquals(20, recordTarget.getAge());
        assertTrue(recordTarget.getEnabled());
    }

    /** FT-018 */
    @Test
    void copyInto_withRegistry_shouldConvertMismatchValue() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("42");

        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, Integer.class, Integer::parseInt));

        final MismatchValueTargetEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(42, copied.getValue());
    }

    /** FT-019 */
    @Test
    void copyInto_withRegistry_shouldOverrideStrictMatchConverters() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        origin.setAge(150);
        origin.setEnabled(true);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");
        target.setAge(18);
        target.setEnabled(false);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::toUpperCase))
                .register(Converter.of(Integer.class, Integer.class, value -> value > 100 ? 0 : value));

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals("ALICE", copied.getName());
        assertEquals(0, copied.getAge());
        assertTrue(copied.getEnabled());
    }

    /** FT-020 */
    @Test
    void copyToRecordClass_withRegistry_shouldConvertMismatchValue() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("bob");
        origin.setValue("99");

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, Integer.class, Integer::parseInt));

        final MismatchRecordTargetEntity copied =
                BeanCopier.copy(origin, MismatchRecordTargetEntity.class, registry);

        assertEquals("bob", copied.name());
        assertEquals(99, copied.value());
    }

    /** FT-021 */
    @Test
    void copyToRecordClass_withRegistry_nullGetter_shouldCallConverter() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName(null);
        origin.setAge(30);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, value -> value == null ? "" : value));

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class, registry);

        assertEquals("", copied.name());
        assertEquals(30, copied.age());
        assertNull(copied.city());
    }

    /** FT-022 */
    @Test
    void copyToBeanClass_withRegistry_shouldCreateAndFillInstance() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName(" alice ");
        origin.setAge(150);
        origin.setEnabled(true);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::trim))
                .register(Converter.of(Integer.class, Integer.class, value -> value > 100 ? 0 : value));

        final TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class, registry);

        assertNotNull(copied);
        assertEquals("alice", copied.getName());
        assertEquals(0, copied.getAge());
        assertTrue(copied.getEnabled());
        assertNull(copied.getNote());
    }

    /** FT-023 */
    @Test
    void copyInto_withEmptyRegistry_shouldDegradeToStrictMatch() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("42");

        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final MismatchValueTargetEntity copied =
                BeanCopier.copyInto(origin, target, ConverterRegistry.empty());

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(50, copied.getValue());
    }

    /** FT-024 */
    @Test
    void copy_withNullRegistry_shouldDegradeToStrictMatch() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("42");

        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final MismatchValueTargetEntity copied = BeanCopier.copyInto(origin, target, null);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(50, copied.getValue());

        final TargetBeanEntity created = BeanCopier.copy(origin, TargetBeanEntity.class, null);

        assertNotNull(created);
        assertEquals("alice", created.getName());
        assertNull(created.getAge());
        assertNull(created.getEnabled());
        assertNull(created.getNote());
    }

    /** FT-025 */
    @Test
    void registry_chainRegister_convertersShouldAllTakeEffect() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName(" alice ");
        origin.setAge(150);
        origin.setEnabled(true);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");
        target.setAge(18);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::trim))
                .register(Converter.of(Integer.class, Integer.class, value -> value > 100 ? 0 : value));

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(0, copied.getAge());
        assertTrue(copied.getEnabled());
    }

    /** FT-026 */
    @Test
    void registry_sameKeyRegisterTwice_latterOverwritesFormer() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("100");

        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, Integer.class, value -> Integer.parseInt(value) + 1))
                .register(Converter.of(String.class, Integer.class, Integer::parseInt));

        final MismatchValueTargetEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals(100, copied.getValue());
    }

    /** FT-027 */
    @Test
    void sameTypePair_mixedRegistryCalls_shouldNotShareConverterEffect() {
        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::toUpperCase));

        final SourceBeanEntity firstOrigin = new SourceBeanEntity();
        firstOrigin.setName("first");
        final TargetBeanEntity firstTarget = new TargetBeanEntity();
        BeanCopier.copyInto(firstOrigin, firstTarget);
        assertEquals("first", firstTarget.getName());

        final SourceBeanEntity secondOrigin = new SourceBeanEntity();
        secondOrigin.setName("second");
        final TargetBeanEntity secondTarget = new TargetBeanEntity();
        BeanCopier.copyInto(secondOrigin, secondTarget, registry);
        assertEquals("SECOND", secondTarget.getName());

        final SourceBeanEntity thirdOrigin = new SourceBeanEntity();
        thirdOrigin.setName("third");
        final TargetBeanEntity thirdTarget = new TargetBeanEntity();
        BeanCopier.copyInto(thirdOrigin, thirdTarget);
        assertEquals("third", thirdTarget.getName());
    }

    /** FT-028 */
    @Test
    void copyInto_withRegistry_nullGetter_shouldSkipConverter() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName(null);
        origin.setAge(25);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");
        target.setAge(18);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, value -> value == null ? "" : value));

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals("old", copied.getName());
        assertEquals(25, copied.getAge());
    }

    /** FT-029 */
    @Test
    void recordToRecord_withRegistry_shouldConvertMatchedComponent() {
        final SourceRecordEntity origin = new SourceRecordEntity(" alice ", 42, true, "extra");

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::trim));

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class, registry);

        assertNotSame(origin, copied);
        assertEquals("alice", copied.name());
        assertEquals(42, copied.age());
        assertNull(copied.city());
    }

    /** FT-030 */
    @Test
    void beanToBean_shouldPairBooleanWrapperIsGetter() {
        final WrapperIsGetterSourceEntity origin = new WrapperIsGetterSourceEntity();
        origin.setName("alice");
        origin.setEnabled(true);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setEnabled(false);

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertTrue(copied.getEnabled());
    }

    /** FT-031 */
    @Test
    void beanToBean_shouldFallbackToGetPrefixedBooleanGetter() {
        final GetOnlyBooleanSourceEntity origin = new GetOnlyBooleanSourceEntity();
        origin.setActive(true);

        final BooleanBeanTargetEntity target = new BooleanBeanTargetEntity();
        target.setName("keep");
        target.setActive(false);

        final BooleanBeanTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("keep", copied.getName());
        assertTrue(copied.isActive());
    }

    /** FT-032 */
    @Test
    void recordToBean_creation_shouldUseComponentAccessorsOnly() {
        final SourceRecordEntity origin = new SourceRecordEntity("bob", 30, true, "extra");

        final TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class);

        assertNotNull(copied);
        assertNotSame(origin, copied);
        assertEquals("bob", copied.getName());
        assertEquals(30, copied.getAge());
        assertTrue(copied.getEnabled());
        assertNull(copied.getNote());
    }

    /** FT-033 */
    @Test
    void beanToRecord_shouldRebuildWithNonPublicCanonicalConstructor() throws Exception {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        @SuppressWarnings("unchecked") final Class<Object> targetClass =
                (Class<Object>) Class.forName(NON_PUBLIC_RECORD_CLASS);

        final Object copied = BeanCopier.copy(origin, targetClass);

        assertNotNull(copied);
        final java.lang.reflect.Method nameAccessor = targetClass.getMethod("name");
        nameAccessor.setAccessible(true);
        assertEquals("alice", nameAccessor.invoke(copied));
    }

    /** FT-034 */
    @Test
    void beanToBean_shouldExcludeSyntheticGetter() {
        final Object origin = SyntheticGetterSourceEntity.newInstance("syn");
        final SyntheticTargetEntity target = new SyntheticTargetEntity();
        target.setToken("old");

        final SyntheticTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("old", copied.getToken());
    }

    /** FT-035 */
    @Test
    void sameTypePair_registryRegisteredLater_shouldTakeEffectOnNextCall() {
        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(Integer.class, Integer.class, value -> value + 1));

        final SourceBeanEntity firstOrigin = new SourceBeanEntity();
        firstOrigin.setName("first");
        firstOrigin.setAge(10);
        final TargetBeanEntity firstTarget = new TargetBeanEntity();
        BeanCopier.copyInto(firstOrigin, firstTarget, registry);
        assertEquals("first", firstTarget.getName());
        assertEquals(11, firstTarget.getAge());

        registry.register(Converter.of(String.class, String.class, String::toUpperCase));

        final SourceBeanEntity secondOrigin = new SourceBeanEntity();
        secondOrigin.setName("second");
        secondOrigin.setAge(10);
        final TargetBeanEntity secondTarget = new TargetBeanEntity();
        BeanCopier.copyInto(secondOrigin, secondTarget, registry);
        assertEquals("SECOND", secondTarget.getName());
        assertEquals(11, secondTarget.getAge());
    }

    /** FT-036 */
    @Test
    void recordRebuild_registryRegisteredLater_shouldRescueComponentOnNextCall() {
        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(Boolean.class, Boolean.class, value -> value));

        final MismatchValueSourceEntity firstOrigin = new MismatchValueSourceEntity();
        firstOrigin.setName("alice");
        firstOrigin.setValue("42");
        final MismatchRecordTargetEntity firstCopy =
                BeanCopier.copy(firstOrigin, MismatchRecordTargetEntity.class, registry);
        assertEquals("alice", firstCopy.name());
        assertNull(firstCopy.value());

        registry.register(Converter.of(String.class, Integer.class, Integer::parseInt));

        final MismatchValueSourceEntity secondOrigin = new MismatchValueSourceEntity();
        secondOrigin.setName("alice");
        secondOrigin.setValue("99");
        final MismatchRecordTargetEntity secondCopy =
                BeanCopier.copy(secondOrigin, MismatchRecordTargetEntity.class, registry);
        assertEquals("alice", secondCopy.name());
        assertEquals(99, secondCopy.value());
        assertNotSame(firstCopy, secondCopy);
    }

    /** FT-037 */
    @Test
    void createEntry_shouldReuseTargetFactoryWhileInPlaceCopyNeedsNoNoArgConstructor() {
        final TargetBeanEntity[] created = new TargetBeanEntity[3];
        for (int round = 0; round < created.length; round++) {
            final SourceBeanEntity origin = new SourceBeanEntity();
            origin.setName("r" + round);

            created[round] = BeanCopier.copy(origin, TargetBeanEntity.class);

            assertEquals("r" + round, created[round].getName());
            assertNull(created[round].getAge());
        }
        assertNotSame(created[0], created[1]);
        assertNotSame(created[1], created[2]);

        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        final PublicArgsOnlyBeanEntity target = new PublicArgsOnlyBeanEntity("keep");

        final PublicArgsOnlyBeanEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
    }

    /** FT-038 */
    @Test
    void copyInto_shouldKeepPrimitiveReferenceAndConverterResultsConsistent() {
        final IntValueSourceEntity primitiveOrigin = new IntValueSourceEntity();
        primitiveOrigin.setValue(7);
        final PrimitiveSetterTargetEntity primitiveTarget = new PrimitiveSetterTargetEntity();

        BeanCopier.copyInto(primitiveOrigin, primitiveTarget);

        assertEquals(7, primitiveTarget.getValue());

        final SourceBeanEntity beanOrigin = new SourceBeanEntity();
        beanOrigin.setName("alice");
        beanOrigin.setAge(20);
        beanOrigin.setEnabled(true);
        final TargetBeanEntity beanTarget = new TargetBeanEntity();

        BeanCopier.copyInto(beanOrigin, beanTarget);

        assertEquals("alice", beanTarget.getName());
        assertEquals(20, beanTarget.getAge());
        assertEquals(Boolean.TRUE, beanTarget.getEnabled());

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(int.class, int.class, value -> value + 1));
        final PrimitiveSetterTargetEntity convertedTarget = new PrimitiveSetterTargetEntity();

        BeanCopier.copyInto(primitiveOrigin, convertedTarget, registry);

        assertEquals(8, convertedTarget.getValue());
    }

    /**
     * FT-039：源与目标都继承 JDK 公开类时，自有属性正常复制，继承成员不参与配对。
     */
    @Test
    void ft039_jdkChildArrayListOwnPropertiesCopied() {
        final JdkChildArrayListSourceEntity origin = new JdkChildArrayListSourceEntity();
        origin.setName("alice");
        origin.setAge(20);
        origin.add("origin-element");

        final JdkChildArrayListTargetEntity target =
                BeanCopier.copy(origin, JdkChildArrayListTargetEntity.class);

        assertEquals("alice", target.getName());
        assertEquals(20, target.getAge());
        assertTrue(target.isEmpty());
        assertEquals(1, origin.size());
    }

    /**
     * FT-040：源与目标都继承 JDK 公开类（HashMap）时，就地写只复制自有属性。
     */
    @Test
    void ft040_jdkChildHashMapOwnPropertiesCopiedInto() {
        final JdkChildHashMapSourceEntity origin = new JdkChildHashMapSourceEntity();
        origin.setName("bob");
        origin.setAge(30);
        origin.put("k", "v");

        final JdkChildHashMapTargetEntity target = new JdkChildHashMapTargetEntity();
        BeanCopier.copyInto(origin, target);

        assertEquals("bob", target.getName());
        assertEquals(30, target.getAge());
        assertTrue(target.isEmpty());
        assertEquals(1, origin.size());
    }

    /** FT-041：8 种基本类型属性经类型化入口逐属性复制，数值与字符不发生错派或窄化。 */
    @Test
    void ft041_allPrimitiveTypesCopiedWithDistinctValues() {
        final AllPrimitiveTypesEntity origin = new AllPrimitiveTypesEntity();
        origin.setIntValue(-1_234_567);
        origin.setLongValue(9_876_543_210L);
        origin.setFloatValue(1.25f);
        origin.setDoubleValue(-64.125d);
        origin.setBooleanValue(true);
        origin.setByteValue((byte) -8);
        origin.setShortValue((short) -1_024);
        origin.setCharValue('Z');
        final AllPrimitiveTypesEntity target = new AllPrimitiveTypesEntity();

        final AllPrimitiveTypesEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals(-1_234_567, target.getIntValue());
        assertEquals(9_876_543_210L, target.getLongValue());
        assertEquals(1.25f, target.getFloatValue(), 0.0f);
        assertEquals(-64.125d, target.getDoubleValue(), 0.0d);
        assertTrue(target.isBooleanValue());
        assertEquals((byte) -8, target.getByteValue());
        assertEquals((short) -1_024, target.getShortValue());
        assertEquals('Z', target.getCharValue());
    }
}
