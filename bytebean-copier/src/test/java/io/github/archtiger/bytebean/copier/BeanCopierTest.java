package io.github.archtiger.bytebean.copier;

import io.github.archtiger.bytebean.copier.internal.CopyKey;
import io.github.archtiger.bytebean.copier.fixtures.entity.AllPrimitiveTypesEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.AbstractBeanTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.BooleanBeanSourceEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.BooleanBeanTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.ComplexTypeSourceEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.ComplexTypeTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.ExtendedNameEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.GetOnlyBooleanSourceEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.IdNameTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.IntValueSourceEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.JdkChildArrayListSourceEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.JdkChildArrayListTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.JdkChildHashMapSourceEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.JdkChildHashMapTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.MismatchRecordTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.MismatchValueSourceEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.MismatchValueTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.NoSetterTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.PrimitiveSetterTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.PublicArgsOnlyBeanEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.RecordTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.SourceBeanEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.SourceRecordEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.SyntheticGetterSourceEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.SyntheticTargetEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.TargetBeanEntity;
import io.github.archtiger.bytebean.copier.fixtures.entity.WrapperIsGetterSourceEntity;
import io.github.archtiger.bytebean.copier.fixtures.loader.IsolatedClassLoader;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BeanCopier 完整功能测试（FT-001 ~ FT-051）。
 * <p>
 */
class BeanCopierTest {

    private static final String NON_PUBLIC_RECORD_CLASS =
            "io.github.archtiger.bytebean.copier.fixtures.entity.NonPublicCanonicalRecordTargetEntity";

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
    void beanToRecord_withNonPublicCanonicalConstructor_shouldThrowIllegalArgumentException() throws Exception {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        @SuppressWarnings("unchecked") final Class<Object> targetClass =
                (Class<Object>) Class.forName(NON_PUBLIC_RECORD_CLASS);

        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(origin, targetClass));

        assertTrue(exception.getMessage().contains("no public canonical constructor"));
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

    /**
     * FT-051：同一类型对连续取计划只构建一次，实例稳定。
     */
    @Test
    void ft051_planCacheSamePairBuildsOnce() {
        final AtomicInteger builds = new AtomicInteger();
        final Function<CopyKey, Object> loader = key -> {
            builds.incrementAndGet();
            return new Object();
        };
        final Cache<CopyKey, Object> cache = Caffeine.newBuilder().weakValues().build();

        final Object first = cache.get(new CopyKey(String.class, Integer.class), loader);
        final Object second = cache.get(new CopyKey(String.class, Integer.class), loader);

        assertSame(first, second);
        assertEquals(1, builds.get(), "新建的相等键应命中同一计划");
    }

    /**
     * FT-042：单层弱值缓存中，计划被 GC 回收后可按同一键重建。
     */
    @Test
    void ft042_planCacheWeakValueCollectedAndRebuilt() throws Exception {
        final AtomicInteger builds = new AtomicInteger();
        final Function<CopyKey, Object> loader = key -> {
            builds.incrementAndGet();
            return new Object();
        };
        final Cache<CopyKey, Object> cache = Caffeine.newBuilder().weakValues().build();
        final CopyKey key = new CopyKey(String.class, Integer.class);

        final WeakReference<Object> valueReference = new WeakReference<>(cache.get(key, loader));
        assertTrue(awaitCleared(cache, valueReference), "无强引用的计划应可回收");

        assertNotNull(cache.get(new CopyKey(String.class, Integer.class), loader));
        assertEquals(2, builds.get(), "计划被回收后应按相等键重建");
    }

    /**
     * FT-043：经生产入口解析计划后，无强引用时缓存键引用的 Class 与 ClassLoader 可卸载。
     */
    @Test
    void ft043_beanCopierCacheDoesNotPinClasses() throws Exception {
        IsolatedClassLoader loader = new IsolatedClassLoader();
        Class<?> sourceClass = defineClass(loader, "unload.Source");
        Class<?> targetClass = defineClass(loader, "unload.Target");
        Object source = sourceClass.getDeclaredConstructor().newInstance();
        Object target = targetClass.getDeclaredConstructor().newInstance();
        assertSame(target, BeanCopier.copyInto(source, target));

        final WeakReference<Class<?>> sourceReference = new WeakReference<>(sourceClass);
        final WeakReference<Class<?>> targetReference = new WeakReference<>(targetClass);
        final WeakReference<ClassLoader> loaderReference = new WeakReference<>(loader);

        // 本地引用会钉住 Class，断言前全部置空，可卸载性只受生产缓存残留影响
        loader = null;
        source = null;
        target = null;
        sourceClass = null;
        targetClass = null;

        final Cache<?, ?> cache = beanCopierCache();
        assertTrue(awaitCleared(cache, sourceReference), "无强引用后来源 Class 应可卸载");
        assertTrue(awaitCleared(cache, targetReference), "无强引用后目标 Class 应可卸载");
        assertTrue(awaitCleared(cache, loaderReference), "目标 ClassLoader 应可卸载");
    }

    /**
     * FT-044：16 个执行单元并发首次取同一计划，只构建一次。
     */
    @Test
    void ft044_planCacheConcurrentFirstBuildOnce() throws Exception {
        final AtomicInteger builds = new AtomicInteger();
        final Function<CopyKey, Object> loader = key -> {
            builds.incrementAndGet();
            return new Object();
        };
        final Cache<CopyKey, Object> cache = Caffeine.newBuilder().weakValues().build();

        final int threadCount = 16;
        final ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        final CyclicBarrier ready = new CyclicBarrier(threadCount);
        final CountDownLatch done = new CountDownLatch(threadCount);
        final Object[] results = new Object[threadCount];

        try {
            for (int i = 0; i < threadCount; i++) {
                final int index = i;
                pool.execute(() -> {
                    try {
                        ready.await();
                        results[index] = cache.get(new CopyKey(String.class, Long.class), loader);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    } finally {
                        done.countDown();
                    }
                });
            }
            assertTrue(done.await(30, TimeUnit.SECONDS), "并发首次取计划超时");
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, builds.get(), "同一类型对只应构建一次");
        for (Object result : results) {
            assertSame(results[0], result);
        }
    }

    /**
     * FT-045：同一类型对交替使用有 / 无 registry，复用同一计划且动态注册立即生效。
     */
    @Test
    void ft045_planCacheRegistryAlternatingReusesPlan() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("42");

        final MismatchValueTargetEntity strictTarget = new MismatchValueTargetEntity();
        strictTarget.setValue(50);
        BeanCopier.copyInto(origin, strictTarget);
        assertEquals(50, strictTarget.getValue(), "无 registry 时类型不匹配应跳过");

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, Integer.class, Integer::parseInt));
        final MismatchValueTargetEntity convertedTarget = new MismatchValueTargetEntity();
        BeanCopier.copyInto(origin, convertedTarget, registry);
        assertEquals(42, convertedTarget.getValue(), "有 registry 时应按计划查表转换");

        final MismatchValueTargetEntity strictAgain = new MismatchValueTargetEntity();
        strictAgain.setValue(50);
        BeanCopier.copyInto(origin, strictAgain);
        assertEquals(50, strictAgain.getValue(), "切回无 registry 后应复用同一计划走严格匹配");

        registry.register(Converter.of(String.class, Integer.class, value -> Integer.parseInt(value) + 1));
        final MismatchValueTargetEntity reconverted = new MismatchValueTargetEntity();
        BeanCopier.copyInto(origin, reconverted, registry);
        assertEquals(43, reconverted.getValue(), "动态注册应对下次调用立即生效");
    }

    /**
     * FT-046：构建失败不写入缓存，重复调用重新构建并给出同类型同消息异常。
     */
    @Test
    void ft046_planCacheFailureIsNotCached() {
        final AtomicInteger builds = new AtomicInteger();
        final Function<CopyKey, Object> loader = key -> {
            builds.incrementAndGet();
            throw new IllegalStateException("plan failure");
        };
        final Cache<CopyKey, Object> cache = Caffeine.newBuilder().weakValues().build();

        final IllegalStateException first = assertThrows(IllegalStateException.class,
                () -> cache.get(new CopyKey(String.class, Short.class), loader));
        final IllegalStateException second = assertThrows(IllegalStateException.class,
                () -> cache.get(new CopyKey(String.class, Short.class), loader));

        assertEquals(first.getMessage(), second.getMessage());
        assertEquals(2, builds.get(), "失败结果不得写入缓存");

        final Object origin = new Object();
        final IllegalArgumentException firstCopy = assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(origin, AbstractBeanTargetEntity.class));
        final IllegalArgumentException secondCopy = assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(origin, AbstractBeanTargetEntity.class));
        assertEquals(firstCopy.getMessage(), secondCopy.getMessage());
    }

    private static Class<?> defineClass(IsolatedClassLoader loader, String name) {
        final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                name.replace('.', '/'), null, "java/lang/Object", null);
        final MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(0, 0);
        constructor.visitEnd();

        // 提供一对同名属性，使解析出的计划持有来源 getter 与目标 setter（Class 的强引用）
        final MethodVisitor getter = writer.visitMethod(Opcodes.ACC_PUBLIC,
                "getValue", "()Ljava/lang/String;", null, null);
        getter.visitCode();
        getter.visitInsn(Opcodes.ACONST_NULL);
        getter.visitInsn(Opcodes.ARETURN);
        getter.visitMaxs(0, 0);
        getter.visitEnd();
        final MethodVisitor setter = writer.visitMethod(Opcodes.ACC_PUBLIC,
                "setValue", "(Ljava/lang/String;)V", null, null);
        setter.visitCode();
        setter.visitInsn(Opcodes.RETURN);
        setter.visitMaxs(0, 0);
        setter.visitEnd();

        writer.visitEnd();
        return loader.define(name, writer.toByteArray());
    }

    private static boolean awaitCleared(Cache<?, ?> cache, WeakReference<?> reference) throws InterruptedException {
        for (int i = 0; i < 60; i++) {
            System.gc();
            Thread.sleep(50);
            cache.cleanUp();
            if (reference.get() == null) {
                return true;
            }
        }
        return false;
    }

    private static Cache<?, ?> beanCopierCache() {
        try {
            final Field field = BeanCopier.class.getDeclaredField("BEAN_COPIER_CACHE");
            field.setAccessible(true);
            return (Cache<?, ?>) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("无法访问 BeanCopier 计划缓存", e);
        }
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

    /** FT-047：defaults() 覆盖字符串到基础类型、时间类型与 UUID 的转换，并可直接用于复制入口。 */
    @Test
    void ft047_defaultsConvertStringToBasicTypes() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue(" 42 ");
        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final MismatchValueTargetEntity copied =
                BeanCopier.copyInto(origin, target, ConverterRegistry.defaults());

        assertSame(target, copied);
        assertEquals(42, copied.getValue());

        final ConverterRegistry defaults = ConverterRegistry.defaults();
        // String → 16 种目标类型全矩阵：每对必须注册且可正确解析。
        assertEquals(Boolean.TRUE, convert(defaults, String.class, Boolean.class, " TRUE "));
        assertEquals(Character.valueOf('A'), convert(defaults, String.class, Character.class, " A "));
        assertEquals(new BigDecimal("12.50"), convert(defaults, String.class, BigDecimal.class, "12.50"));
        assertEquals(LocalDate.of(2024, 1, 2), convert(defaults, String.class, LocalDate.class, "2024-01-02"));
        final String uuid = "6f1c0f0e-2a1b-4c3d-8e9f-0a1b2c3d4e5f";
        assertEquals(UUID.fromString(uuid), convert(defaults, String.class, UUID.class, uuid));

        assertEquals(42L, convert(defaults, String.class, Long.class, "42"));
        assertEquals((short) 42, convert(defaults, String.class, Short.class, "42"));
        assertEquals((byte) 42, convert(defaults, String.class, Byte.class, "42"));
        assertEquals(12.5D, convert(defaults, String.class, Double.class, "12.5"));
        assertEquals(12.5F, convert(defaults, String.class, Float.class, "12.5"));
        assertEquals(new BigInteger("42"), convert(defaults, String.class, BigInteger.class, "42"));
        assertEquals(LocalDateTime.of(2024, 1, 2, 3, 4, 5),
                convert(defaults, String.class, LocalDateTime.class, "2024-01-02T03:04:05"));
        assertEquals(LocalTime.of(3, 4, 5), convert(defaults, String.class, LocalTime.class, "03:04:05"));
        assertEquals(Instant.parse("2024-01-02T03:04:05Z"),
                convert(defaults, String.class, Instant.class, "2024-01-02T03:04:05Z"));
        assertEquals(Duration.ofSeconds(3600), convert(defaults, String.class, Duration.class, "PT1H"));
    }

    /** FT-048：非法输入抛 IllegalArgumentException，消息带目标类型并保留原始 cause。 */
    @Test
    void ft048_defaultsRejectInvalidInput() {
        final ConverterRegistry defaults = ConverterRegistry.defaults();

        final IllegalArgumentException notNumber = assertThrows(IllegalArgumentException.class,
                () -> convert(defaults, String.class, Integer.class, "abc"));
        assertEquals("Cannot convert 'abc' to Integer", notNumber.getMessage());
        assertNotNull(notNumber.getCause());

        final IllegalArgumentException notBoolean = assertThrows(IllegalArgumentException.class,
                () -> convert(defaults, String.class, Boolean.class, "yes"));
        assertEquals("Cannot convert 'yes' to Boolean", notBoolean.getMessage());

        final IllegalArgumentException notCharacter = assertThrows(IllegalArgumentException.class,
                () -> convert(defaults, String.class, Character.class, "ab"));
        assertEquals("Cannot convert 'ab' to Character", notCharacter.getMessage());
    }

    /** FT-049：null 输入返回 null，数值转字符串与无损拓宽可用。 */
    @Test
    void ft049_defaultsHandleNullAndNumericWidening() {
        final ConverterRegistry defaults = ConverterRegistry.defaults();

        assertNull(convert(defaults, String.class, Integer.class, null));
        assertNull(convert(defaults, Integer.class, String.class, null));

        // 数值 → String 反向对全矩阵（Integer/Long/Short/Byte/BigDecimal → String）。
        assertEquals("42", convert(defaults, Integer.class, String.class, 42));
        assertEquals("42", convert(defaults, Long.class, String.class, 42L));
        assertEquals("42", convert(defaults, Short.class, String.class, (short) 42));
        assertEquals("42", convert(defaults, Byte.class, String.class, (byte) 42));
        assertEquals("42", convert(defaults, BigDecimal.class, String.class, new BigDecimal("42")));

        // 无损拓宽全矩阵：Integer/Short/Byte → Long/Double/BigDecimal，Long → BigDecimal。
        assertEquals(42L, convert(defaults, Integer.class, Long.class, 42));
        assertEquals(42D, convert(defaults, Integer.class, Double.class, 42));
        assertEquals(new BigDecimal("42"), convert(defaults, Integer.class, BigDecimal.class, 42));

        assertEquals(42L, convert(defaults, Short.class, Long.class, (short) 42));
        assertEquals(42D, convert(defaults, Short.class, Double.class, (short) 42));
        assertEquals(new BigDecimal("42"), convert(defaults, Short.class, BigDecimal.class, (short) 42));

        assertEquals(42L, convert(defaults, Byte.class, Long.class, (byte) 42));
        assertEquals(42D, convert(defaults, Byte.class, Double.class, (byte) 42));
        assertEquals(new BigDecimal("42"), convert(defaults, Byte.class, BigDecimal.class, (byte) 42));

        assertEquals(new BigDecimal("42"), convert(defaults, Long.class, BigDecimal.class, 42L));
    }

    /** FT-050：defaults() 每次返回新实例，覆盖其中一对不影响其它实例。 */
    @Test
    void ft050_defaultsInstancesAreIsolatedAndOverridable() {
        final ConverterRegistry overridden = ConverterRegistry.defaults()
                .register(Converter.of(String.class, Integer.class, s -> 0));
        final ConverterRegistry untouched = ConverterRegistry.defaults();

        assertNotSame(overridden, untouched);
        assertEquals(Integer.valueOf(0), convert(overridden, String.class, Integer.class, "42"));
        assertEquals(Integer.valueOf(42), convert(untouched, String.class, Integer.class, "42"));
    }

    /** FT-052：克隆 Bean 返回同类新实例，属性一致且互不影响。 */
    @Test
    void ft052_cloneBeanCreatesIndependentInstance() {
        final TargetBeanEntity origin = new TargetBeanEntity();
        origin.setName("alice");
        origin.setAge(20);
        origin.setEnabled(true);

        final TargetBeanEntity cloned = BeanCopier.clone(origin);

        assertNotSame(origin, cloned);
        assertEquals("alice", cloned.getName());
        assertEquals(20, cloned.getAge());
        assertTrue(cloned.getEnabled());

        cloned.setName("bob");
        assertEquals("alice", origin.getName());
    }

    /** FT-053：克隆 Record 按规范构造器重建，值一致且为新实例。 */
    @Test
    void ft053_cloneRecordUsesCanonicalConstructor() {
        final RecordTargetEntity origin = new RecordTargetEntity("alice", 20, "city");

        final RecordTargetEntity cloned = BeanCopier.clone(origin);

        assertNotSame(origin, cloned);
        assertEquals(origin, cloned);
    }

    /** FT-054：克隆是浅拷贝，引用属性与来源共享同一实例。 */
    @Test
    void ft054_cloneIsShallowCopy() {
        final ComplexTypeSourceEntity origin = new ComplexTypeSourceEntity();
        origin.setTags(List.of("a", "b"));
        origin.setMetadata(Map.of("k", "v"));

        final ComplexTypeSourceEntity cloned = BeanCopier.clone(origin);

        assertNotSame(origin, cloned);
        assertSame(origin.getTags(), cloned.getTags());
        assertSame(origin.getMetadata(), cloned.getMetadata());
    }

    /** FT-055：克隆 null 与不可实例化类型按既有入口语义失败。 */
    @Test
    void ft055_cloneRejectsNullAndNonInstantiable() {
        assertThrows(NullPointerException.class, () -> BeanCopier.clone(null));
        assertThrows(IllegalArgumentException.class, () -> BeanCopier.clone(Thread.State.NEW));
    }

    /** FT-056：计划缓存设有条数上限与访问过期，避免极端场景无界增长。 */
    @Test
    void ft056_planCacheIsBounded() {
        final Cache<?, ?> cache = beanCopierCache();

        assertEquals(2048L, cache.policy().eviction().orElseThrow().getMaximum());
        assertEquals(Duration.ofMinutes(10),
                cache.policy().expireAfterAccess().orElseThrow().getExpiresAfter());
    }

    @SuppressWarnings("unchecked")
    private static <F, T> T convert(ConverterRegistry registry, Class<F> fromType, Class<T> toType, F value) {
        final Converter<?, ?> converter = registry.lookup(new ConverterKey(fromType, toType));
        assertNotNull(converter, "missing converter: " + fromType.getSimpleName() + " -> " + toType.getSimpleName());
        return ((Converter<F, T>) converter).convert(value);
    }
}
