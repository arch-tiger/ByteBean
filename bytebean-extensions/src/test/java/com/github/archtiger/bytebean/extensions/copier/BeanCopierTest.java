package com.github.archtiger.bytebean.extensions.copier;

import com.github.archtiger.bytebean.extensions.fixtures.entity.BooleanBeanSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.BooleanBeanTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.ComplexTypeSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.ComplexTypeTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.ExtendedNameEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.IdNameTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.MismatchRecordTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.MismatchValueSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.MismatchValueTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.NoSetterTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.RecordTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.SourceBeanEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.SourceRecordEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.TargetBeanEntity;
import org.junit.jupiter.api.Test;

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
 * BeanCopier 完整功能测试（FT-001 ~ FT-013）。
 * <p>
 * 用例定义见 docs/extensions/测试用例/BeanCopier测试用例.md。
 */
class BeanCopierTest {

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
        assertEquals(true, copied.getEnabled());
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
        assertEquals(true, copied.getEnabled());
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
        final List<String> tags = List.of("tag1", "tag2");
        final Map<String, String> metadata = Map.of("key1", "value1");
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
        assertEquals(true, copied.getEnabled());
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
        final RecordTargetEntity previous = new RecordTargetEntity("old", 30, "sh");

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class);

        assertNotSame(previous, copied);
        assertEquals("new", copied.name());
        assertEquals(25, copied.age());
        assertNull(copied.city());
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
        final RecordTargetEntity previous = new RecordTargetEntity("old", 40, "bj");

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class);

        assertNotSame(previous, copied);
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
            assertEquals(true, copied.getEnabled());
        }
    }

    /** FT-014 */
    @Test
    void copyToBeanClass_withBeanOrigin_shouldCreateNewFilledInstance() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        origin.setAge(null);
        origin.setEnabled(true);
        final TargetBeanEntity previous = new TargetBeanEntity();

        final TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class);

        assertNotNull(copied);
        assertNotSame(previous, copied);
        assertEquals("alice", copied.getName());
        assertNull(copied.getAge());
        assertEquals(true, copied.getEnabled());
        assertNull(copied.getNote());
        assertEquals("alice", origin.getName());
    }

    /** FT-015 */
    @Test
    void copyToBeanClass_withRecordOrigin_shouldCreateNewFilledInstance() {
        final SourceRecordEntity origin = new SourceRecordEntity("bob", null, true, "ignored");
        final TargetBeanEntity previous = new TargetBeanEntity();

        final TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class);

        assertNotNull(copied);
        assertNotSame(previous, copied);
        assertEquals("bob", copied.getName());
        assertNull(copied.getAge());
        assertEquals(true, copied.getEnabled());
        assertNull(copied.getNote());
    }

    /** FT-016 */
    @Test
    void repeatedRecordRebuildsOfSameTypePair_shouldReturnDistinctInstances() {
        final RecordTargetEntity first = BeanCopier.copy(
                new SourceRecordEntity("alice", 25, true, "x"), RecordTargetEntity.class);
        final RecordTargetEntity second = BeanCopier.copy(
                new SourceRecordEntity("alice", 25, true, "x"), RecordTargetEntity.class);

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
    void cacheKeyedByTypePair_shouldNotMixPlansAcrossOriginTypes() {
        final SourceBeanEntity beanOrigin = new SourceBeanEntity();
        beanOrigin.setName("bean");

        final SourceRecordEntity recordOrigin = new SourceRecordEntity("record", 20, true, "extra");

        final TargetBeanEntity beanTarget = new TargetBeanEntity();
        beanTarget.setNote("keep-bean");
        final TargetBeanEntity recordTarget = new TargetBeanEntity();
        recordTarget.setNote("keep-record");

        final TargetBeanEntity beanCopied = BeanCopier.copyInto(beanOrigin, beanTarget);
        final TargetBeanEntity recordCopied = BeanCopier.copyInto(recordOrigin, recordTarget);

        assertSame(beanTarget, beanCopied);
        assertEquals("bean", beanCopied.getName());
        assertEquals("keep-bean", beanCopied.getNote());

        assertSame(recordTarget, recordCopied);
        assertEquals("record", recordCopied.getName());
        assertEquals(20, recordCopied.getAge());
        assertEquals(true, recordCopied.getEnabled());
        assertEquals("keep-record", recordCopied.getNote());
    }
}
