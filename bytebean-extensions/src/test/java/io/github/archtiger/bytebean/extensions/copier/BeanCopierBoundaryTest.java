package io.github.archtiger.bytebean.extensions.copier;

import io.github.archtiger.bytebean.extensions.fixtures.entity.AbstractBeanTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.BooleanBeanTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.BoxedValueSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.CovariantDataTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.DualBooleanGetterSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.EmptyRecordTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.EnumBeanTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.ExtendedNameEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.GetterlessSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.HiddenFieldChildEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.IdNameTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.IntValueSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.JdkChildArrayListSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.MismatchValueSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.CountingGetterSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.MismatchValueTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.NoSetterTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.NonPublicGetterSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.NonPublicSetterTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.ObjectMethodTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.ObjectOnlySourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.OverloadedGetterSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.OverloadedSetterTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.PrimitiveRecordTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.PrimitiveSetterTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.PrivateNoArgCtorBeanEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.PublicArgsOnlyBeanEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.PublicFieldSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.RecordTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SetterInterfaceTarget;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SourceBeanEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SourceRecordEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.StaticAccessorSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.SubTypeValueTargetEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.TargetBeanEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.UnmatchedSourceEntity;
import io.github.archtiger.bytebean.extensions.fixtures.entity.WideCtorRecordTargetEntity;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BeanCopier 极端边界测试（EB-001 ~ EB-008、EB-010 ~ EB-016、EB-018 ~ EB-049）。
 * <p>
 * 废弃编号 EB-009、EB-017 不保留。
 */
class BeanCopierBoundaryTest {

    /** EB-001 */
    @Test
    void copyInto_withNullOrigin_shouldThrowNpeAndKeepTargetUntouched() {
        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");

        final NullPointerException exception =
                assertThrows(NullPointerException.class, () -> BeanCopier.copyInto(null, target));

        assertTrue(exception.getMessage().contains("origin"));
        assertEquals("old", target.getName());
    }

    /** EB-002 */
    @Test
    void copyInto_withNullTarget_shouldThrowNpe() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final NullPointerException exception =
                assertThrows(NullPointerException.class, () -> BeanCopier.copyInto(origin, null));

        assertTrue(exception.getMessage().contains("target"));
    }

    /** EB-003 */
    @Test
    void beanToBean_withGetterlessSource_shouldKeepTargetUntouched() {
        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("keep");

        final TargetBeanEntity copied = BeanCopier.copyInto(new GetterlessSourceEntity(), target);

        assertSame(target, copied);
        assertEquals("keep", copied.getName());
    }

    /** EB-004 */
    @Test
    void beanToBean_withSetterlessTarget_shouldKeepTargetUntouched() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final NoSetterTargetEntity target = new NoSetterTargetEntity();

        final NoSetterTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("keep", copied.getTitle());
    }

    /** EB-005 */
    @Test
    void beanToRecord_withMissingPrimitiveComponentValue_shouldThrowOnRebuild() {
        assertThrows(NullPointerException.class,
                () -> BeanCopier.copy(new GetterlessSourceEntity(), PrimitiveRecordTargetEntity.class));
    }

    /** EB-006 */
    @Test
    void beanToRecord_withFullyUnmatchedSource_shouldFillAllNullComponents() {
        final UnmatchedSourceEntity origin = new UnmatchedSourceEntity();
        origin.setLabel("only");

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class);

        assertNull(copied.name());
        assertNull(copied.age());
        assertNull(copied.city());
    }

    /** EB-007 */
    @Test
    void beanToBean_withOverloadedGetter_shouldPairNoArgGetter() {
        final OverloadedGetterSourceEntity origin = new OverloadedGetterSourceEntity();
        origin.setAge(33);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setAge(1);

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals(33, copied.getAge());
    }

    /** EB-008 */
    @Test
    void beanToBean_withOverloadedSetter_shouldPairSingleArgSetter() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final OverloadedSetterTargetEntity target = new OverloadedSetterTargetEntity();
        target.setName("old");

        final OverloadedSetterTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
    }

    /** EB-010 */
    @Test
    void beanToBean_withCovariantGetter_shouldKeepSubclassDeclaration() {
        final ExtendedNameEntity origin = new ExtendedNameEntity();
        origin.setData("child-data");

        final CovariantDataTargetEntity target = new CovariantDataTargetEntity();
        target.setData("old");

        final CovariantDataTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("child-data", copied.getData());
    }

    /** EB-011 */
    @Test
    void beanToBean_withStaticAccessorsOnly_shouldSkipThem() {
        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");

        final TargetBeanEntity copied = BeanCopier.copyInto(new StaticAccessorSourceEntity(), target);

        assertSame(target, copied);
        assertEquals("old", copied.getName());
    }

    /** EB-012 */
    @Test
    void beanToRecord_withExtraWideConstructor_shouldUseCanonicalConstructor() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("canonical");

        final WideCtorRecordTargetEntity copied =
                BeanCopier.copy(origin, WideCtorRecordTargetEntity.class);

        assertEquals("canonical", copied.name());
    }

    /** EB-013 */
    @Test
    void beanToRecord_withPrimitiveComponentMatched_shouldRebuildSuccessfully() {
        final IntValueSourceEntity origin = new IntValueSourceEntity();
        origin.setValue(42);

        final PrimitiveRecordTargetEntity copied =
                BeanCopier.copy(origin, PrimitiveRecordTargetEntity.class);

        assertEquals(42, copied.value());
    }

    /** EB-014 */
    @Test
    void copyInto_withRecordInstanceTarget_shouldThrowIllegalArgumentException() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        final RecordTargetEntity recordTarget = new RecordTargetEntity("old", 30, "sh");

        final IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> BeanCopier.copyInto(origin, recordTarget));

        assertTrue(exception.getMessage().contains("Record"));
        assertTrue(exception.getMessage().contains("copy(origin, RecordTargetEntity.class)"));
    }

    /** EB-015 */
    @Test
    void copy_withNullTargetClass_shouldThrowNpe() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final NullPointerException exception =
                assertThrows(NullPointerException.class,
                        () -> BeanCopier.copy(origin, (Class<TargetBeanEntity>) null));

        assertTrue(exception.getMessage().contains("targetClass"));
    }

    /** EB-016 */
    @Test
    void copy_withNullOrigin_shouldThrowNpe() {
        final NullPointerException exception =
                assertThrows(NullPointerException.class, () -> BeanCopier.copy(null, TargetBeanEntity.class));

        assertTrue(exception.getMessage().contains("origin"));
    }

    /** EB-018 */
    @Test
    void copyToBeanClass_withPublicArgsConstructorOnly_shouldThrowIllegalArgumentException() {
        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(new SourceBeanEntity(), PublicArgsOnlyBeanEntity.class));

        assertTrue(exception.getMessage().contains("no-arg constructor"));
    }

    /** EB-019 */
    @Test
    void copyToAbstractBeanClass_shouldThrowIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(new SourceBeanEntity(), AbstractBeanTargetEntity.class));
    }

    /** EB-020 */
    @Test
    void copyToInterfaceClass_shouldThrowIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(new SourceBeanEntity(), SetterInterfaceTarget.class));
    }

    /** EB-021 */
    @Test
    void copyToEnumClass_shouldThrowIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(new SourceBeanEntity(), EnumBeanTargetEntity.class));
    }

    /** EB-022 */
    @Test
    void copyInto_withBoxedGetterAndPrimitiveSetter_shouldSkipUnboxing() {
        final BoxedValueSourceEntity origin = new BoxedValueSourceEntity();
        origin.setValue(7);

        final PrimitiveSetterTargetEntity target = new PrimitiveSetterTargetEntity();
        target.setValue(0);

        final PrimitiveSetterTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals(0, copied.getValue());
    }

    /** EB-023 */
    @Test
    void copyToRecord_withBoxedGetterForPrimitiveComponent_shouldThrowNpe() {
        final BoxedValueSourceEntity origin = new BoxedValueSourceEntity();
        origin.setValue(7);

        assertThrows(NullPointerException.class,
                () -> BeanCopier.copy(origin, PrimitiveRecordTargetEntity.class));
    }

    /** EB-024 */
    @Test
    void copyInto_withHiddenFieldChildGetter_shouldKeepChildDeclaration() {
        final HiddenFieldChildEntity origin = new HiddenFieldChildEntity();
        origin.setData("child");

        final CovariantDataTargetEntity target = new CovariantDataTargetEntity();
        target.setData("old");

        final CovariantDataTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("child", copied.getData());
    }

    /** EB-025 */
    @Test
    void copyInto_withSameOriginAndTarget_shouldReturnSameInstance() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        origin.setEnabled(true);

        final SourceBeanEntity copied = BeanCopier.copyInto(origin, origin);

        assertSame(origin, copied);
        assertEquals("alice", copied.getName());
        assertNull(copied.getAge());
        assertTrue(copied.getEnabled());
    }

    /** EB-026 */
    @Test
    void copyToZeroComponentRecord_shouldCreateInstance() {
        final EmptyRecordTargetEntity copied =
                BeanCopier.copy(new SourceBeanEntity(), EmptyRecordTargetEntity.class);

        assertNotNull(copied);
    }

    /** EB-027 */
    @Test
    void copyToBeanClass_withPrivateNoArgConstructorOnly_shouldThrowIllegalArgumentException() {
        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(new SourceBeanEntity(), PrivateNoArgCtorBeanEntity.class));

        assertTrue(exception.getMessage().contains("no public no-arg constructor"));
    }

    /** EB-028 */
    @Test
    void copyInto_withRegistryNoMatchingConverter_mismatchField_shouldSkip() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("42");

        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, value -> value))
                .register(Converter.of(Integer.class, Integer.class, value -> value));

        final MismatchValueTargetEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(50, copied.getValue());
    }

    /** EB-029 */
    @Test
    void copyInto_withConverterThrowingException_shouldPropagateWithoutRollback() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("42");

        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, Integer.class, value -> {
                    throw new IllegalStateException("boom");
                }));

        final IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> BeanCopier.copyInto(origin, target, registry));

        assertEquals("boom", exception.getMessage());
        assertEquals("alice", target.getName());
        assertEquals(50, target.getValue());
    }

    /** EB-030 */
    @Test
    void copyInto_withConverterReturningNull_shouldSkipSetter() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("42");

        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, Integer.class, value -> null));

        final MismatchValueTargetEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(50, copied.getValue());
    }

    /** EB-031 */
    @Test
    void copyIntoRecordTarget_withRegistry_shouldStillThrowIllegalArgumentException() {
        final SourceRecordEntity origin = new SourceRecordEntity("alice", 25, true, "extra");
        final RecordTargetEntity recordTarget = new RecordTargetEntity("old", 30, "bj");
        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::toUpperCase));

        final IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class,
                        () -> BeanCopier.copyInto(origin, recordTarget, registry));

        assertTrue(exception.getMessage().contains("Record"));
        assertTrue(exception.getMessage().contains("copy(origin"));
    }

    /** EB-032 */
    @Test
    void registry_registerNullConverter_shouldThrowNpe() {
        final NullPointerException exception =
                assertThrows(NullPointerException.class, () -> new ConverterRegistry().register(null));

        assertTrue(exception.getMessage().contains("converter must not be null"));
    }

    /** EB-033 */
    @Test
    void registry_registerAllNull_shouldThrowNpe() {
        final NullPointerException exception =
                assertThrows(NullPointerException.class, () -> new ConverterRegistry().registerAll(null));

        assertTrue(exception.getMessage().contains("converters must not be null"));
    }

    /** EB-034 */
    @Test
    void registry_emptySingleton_register_shouldThrowUnsupportedOperationException() {
        assertThrows(UnsupportedOperationException.class,
                () -> ConverterRegistry.empty().register(
                        Converter.of(String.class, Integer.class, Integer::parseInt)));
    }

    /** EB-035：fromType 为 null */
    @Test
    void converter_of_withNullFromType_shouldThrowNpe() {
        final NullPointerException exception = assertThrows(NullPointerException.class,
                () -> Converter.<String, Integer>of(null, Integer.class, Integer::parseInt));

        assertTrue(exception.getMessage().contains("fromType must not be null"));
    }

    /** EB-035：toType 为 null */
    @Test
    void converter_of_withNullToType_shouldThrowNpe() {
        final NullPointerException exception = assertThrows(NullPointerException.class,
                () -> Converter.<String, Integer>of(String.class, null, Integer::parseInt));

        assertTrue(exception.getMessage().contains("toType must not be null"));
    }

    /** EB-035：转换函数为 null */
    @Test
    void converter_of_withNullFunction_shouldThrowNpe() {
        final NullPointerException exception = assertThrows(NullPointerException.class,
                () -> Converter.<String, Integer>of(String.class, Integer.class, null));

        assertTrue(exception.getMessage().contains("fn must not be null"));
    }

    /** EB-036：getKey 返回 null */
    @Test
    void registry_registerConverterWithNullKey_shouldThrowIae() {
        final Converter<String, Integer> nullKeyConverter = new Converter<>() {
            @Override
            public ConverterKey getKey() {
                return null;
            }

            @Override
            public Integer convert(String from) {
                return Integer.parseInt(from);
            }
        };

        final IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class,
                        () -> new ConverterRegistry().register(nullKeyConverter));

        assertTrue(exception.getMessage().contains("converter.getKey() must return a non-null ConverterKey"));
    }

    /** EB-036：ConverterKey.fromType 为 null */
    @Test
    void registry_registerConverterWithNullFromType_shouldThrowIae() {
        final Converter<String, Integer> nullFromTypeConverter = new Converter<>() {
            @Override
            public ConverterKey getKey() {
                return new ConverterKey(null, Integer.class);
            }

            @Override
            public Integer convert(String from) {
                return Integer.parseInt(from);
            }
        };

        final IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class,
                        () -> new ConverterRegistry().register(nullFromTypeConverter));

        assertTrue(exception.getMessage().contains("non-null fromType/toType"));
    }

    /** EB-036：ConverterKey.toType 为 null */
    @Test
    void registry_registerConverterWithNullToType_shouldThrowIae() {
        final Converter<String, Integer> nullToTypeConverter = new Converter<>() {
            @Override
            public ConverterKey getKey() {
                return new ConverterKey(String.class, null);
            }

            @Override
            public Integer convert(String from) {
                return Integer.parseInt(from);
            }
        };

        final IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class,
                        () -> new ConverterRegistry().register(nullToTypeConverter));

        assertTrue(exception.getMessage().contains("non-null fromType/toType"));
    }

    /** EB-037 */
    @Test
    void registry_registerAllWithNullElement_shouldKeepPreviouslyRegisteredConverter() {
        final ConverterRegistry registry = new ConverterRegistry();

        final NullPointerException exception = assertThrows(NullPointerException.class,
                () -> registry.registerAll(Arrays.asList(
                        Converter.of(String.class, Integer.class, Integer::parseInt),
                        null)));

        assertTrue(exception.getMessage().contains("converter must not be null"));
        assertNotNull(registry.lookup(new ConverterKey(String.class, Integer.class)));
        assertNull(registry.lookup(new ConverterKey(Integer.class, String.class)));
    }

    /** EB-038 */
    @Test
    void beanToBean_withBothIsAndGetGetter_shouldPreferIsGetter() {
        final DualBooleanGetterSourceEntity origin = new DualBooleanGetterSourceEntity();

        final BooleanBeanTargetEntity target = new BooleanBeanTargetEntity();
        target.setActive(false);

        final BooleanBeanTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertTrue(copied.isActive());
    }

    /** EB-039 */
    @Test
    void beanToBean_withNonPublicGetters_shouldCopyOnlyPublicGetter() {
        final NonPublicGetterSourceEntity origin = new NonPublicGetterSourceEntity();
        origin.setName("alice");
        origin.setAge(20);
        origin.setEnabled(true);
        origin.setNote("x");

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");
        target.setAge(0);
        target.setEnabled(false);
        target.setNote("");

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(0, copied.getAge());
        assertEquals(false, copied.getEnabled());
        assertEquals("", copied.getNote());
    }

    /** EB-040 */
    @Test
    void beanToBean_withNonPublicSetters_shouldWriteOnlyPublicSetter() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        origin.setAge(20);
        origin.setEnabled(true);

        final NonPublicSetterTargetEntity target = new NonPublicSetterTargetEntity();
        target.initValues("old", 0, false, "");

        final NonPublicSetterTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(0, copied.getAge());
        assertEquals(false, copied.getEnabled());
        assertEquals("", copied.getNote());
    }

    /** EB-041 */
    @Test
    void copyInto_withRegistryOnlyForAssignableTypePair_shouldSkipMismatch() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("42");

        final SubTypeValueTargetEntity target = new SubTypeValueTargetEntity();
        target.setName("old");
        target.setValue(0);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(Object.class, Object.class, value -> 99));

        final SubTypeValueTargetEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(0, copied.getValue());
    }

    /** EB-042 */
    @Test
    void copyToRecordClass_withConverterThrowingException_shouldPropagate() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, value -> {
                    throw new IllegalStateException("rebuild-boom");
                }));

        final IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> BeanCopier.copy(origin, RecordTargetEntity.class, registry));

        assertEquals("rebuild-boom", exception.getMessage());
        assertEquals("alice", origin.getName());
    }

    /** EB-043 */
    @Test
    void beanToBean_withPublicFieldButNoGetter_shouldSkipField() {
        final PublicFieldSourceEntity origin = new PublicFieldSourceEntity();
        origin.name = "alice";

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("old", copied.getName());
    }

    /** EB-044 */
    @Test
    void beanToBean_withObjectDeclaredMethodsOnly_shouldSkipThem() {
        final ObjectMethodTargetEntity target = new ObjectMethodTargetEntity();
        target.setToString("old");
        target.setName("keep");

        final ObjectMethodTargetEntity copied =
                BeanCopier.copyInto(new ObjectOnlySourceEntity(), target);

        assertSame(target, copied);
        assertEquals("old", target.getToString());
        assertEquals("keep", target.getName());
    }

    /** EB-045 */
    @Test
    void copyInto_withRegistry_inheritedSourceNullValue_shouldSkipConverterOnWarmPlan() {
        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::toUpperCase));

        final ExtendedNameEntity firstOrigin = new ExtendedNameEntity();
        firstOrigin.setId(7);
        firstOrigin.setName("child");
        final IdNameTargetEntity firstTarget = new IdNameTargetEntity();
        BeanCopier.copyInto(firstOrigin, firstTarget, registry);
        assertEquals("CHILD", firstTarget.getName());
        assertEquals(7, firstTarget.getId());

        final ExtendedNameEntity secondOrigin = new ExtendedNameEntity();
        secondOrigin.setId(7);
        secondOrigin.setName(null);
        final IdNameTargetEntity secondTarget = new IdNameTargetEntity();
        secondTarget.setName("old");
        BeanCopier.copyInto(secondOrigin, secondTarget, registry);
        assertEquals("old", secondTarget.getName());
        assertEquals(7, secondTarget.getId());
    }

    /** EB-046 */
    @Test
    void copyInto_alternatingRegistries_shouldNotLeakConverterConfiguration() {
        final ConverterRegistry upper = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::toUpperCase));
        final ConverterRegistry trim = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::trim));

        final ConverterRegistry[] registries = {upper, trim, upper};
        final String[] expected = {" ALICE ", "alice", " ALICE "};
        for (int i = 0; i < registries.length; i++) {
            final SourceBeanEntity origin = new SourceBeanEntity();
            origin.setName(" alice ");
            final TargetBeanEntity target = new TargetBeanEntity();

            BeanCopier.copyInto(origin, target, registries[i]);

            assertEquals(expected[i], target.getName());
        }
    }

    /** EB-047 */
    @Test
    void copyInto_switchingRegistry_shouldKeepTypedEntryResultsConsistent() {
        final IntValueSourceEntity origin = new IntValueSourceEntity();
        origin.setValue(7);

        final PrimitiveSetterTargetEntity first = new PrimitiveSetterTargetEntity();
        BeanCopier.copyInto(origin, first);
        assertEquals(7, first.getValue());

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(int.class, int.class, value -> value + 1));
        final PrimitiveSetterTargetEntity second = new PrimitiveSetterTargetEntity();
        BeanCopier.copyInto(origin, second, registry);
        assertEquals(8, second.getValue());

        final PrimitiveSetterTargetEntity third = new PrimitiveSetterTargetEntity();
        BeanCopier.copyInto(origin, third);
        assertEquals(7, third.getValue());
    }

    /**
     * EB-048：以 JDK 公开类本身为目标时没有可配对属性，返回空实例且不抛访问异常。
     */
    @Test
    void eb048JdkClassTargetYieldsEmptyInstance() {
        final JdkChildArrayListSourceEntity origin = new JdkChildArrayListSourceEntity();
        origin.setName("alice");
        origin.setAge(20);

        final ArrayList<?> target = BeanCopier.copy(origin, ArrayList.class);

        assertNotNull(target);
        assertTrue(target.isEmpty());
        assertEquals("alice", origin.getName());
    }

    /**
     * EB-049：清空计划缓存后复制能力不变，空缓存上重复清理也不报错。
     */
    @Test
    void eb049ClearCachesKeepsCopyUsable() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final TargetBeanEntity first = BeanCopier.copy(origin, TargetBeanEntity.class);
        assertEquals("alice", first.getName());

        BeanCopier.clearCaches();
        BeanCopier.clearCaches();

        final TargetBeanEntity second = BeanCopier.copy(origin, TargetBeanEntity.class);
        assertEquals("alice", second.getName());

        final TargetBeanEntity third = new TargetBeanEntity();
        BeanCopier.copyInto(origin, third);
        assertEquals("alice", third.getName());
    }

    /**
     * EB-050：registry 非空但该属性未命中 converter 时按类型不匹配跳过，不调用来源 getter。
     */
    @Test
    void copyInto_withoutMatchingConverter_shouldNotInvokeSourceGetter() {
        final CountingGetterSourceEntity origin = new CountingGetterSourceEntity();
        origin.setValue("42");

        final MismatchValueTargetEntity first = new MismatchValueTargetEntity();
        first.setValue(50);
        final ConverterRegistry unrelated = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::trim));
        BeanCopier.copyInto(origin, first, unrelated);
        assertEquals(50, first.getValue(), "未命中 converter 且类型不匹配应跳过");
        assertEquals(0, origin.getReads(), "跳过时不调用来源 getter");

        final MismatchValueTargetEntity second = new MismatchValueTargetEntity();
        second.setValue(50);
        final ConverterRegistry matching = new ConverterRegistry()
                .register(Converter.of(String.class, Integer.class, Integer::parseInt));
        BeanCopier.copyInto(origin, second, matching);
        assertEquals(42, second.getValue(), "命中 converter 时转换写入");
        assertEquals(1, origin.getReads(), "命中 converter 时才调用来源 getter");
    }

}

