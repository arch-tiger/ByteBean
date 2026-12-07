package com.github.archtiger.bytebean.extensions.copier;

import com.github.archtiger.bytebean.extensions.fixtures.entity.BooleanBeanSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.BooleanBeanTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.ComplexTypeSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.ComplexTypeTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.ExtendedNameEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.GetOnlyBooleanSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.IdNameTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.MismatchRecordTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.MismatchValueSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.MismatchValueTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.NoSetterTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.RecordTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.SourceBeanEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.SourceRecordEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.TargetBeanEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.WrapperIsGetterSourceEntity;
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
 * BeanCopier 完整功能测试（FT-001 ~ FT-029）。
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

    // ========================================================================
    // Converter 功能用例（FT-018 ~ FT-029）
    // ========================================================================

    /** FT-018：bean→bean 就地写，类型 mismatch converter 救回（String→Integer） */
    @Test
    void copyInto_withRegistry_shouldConvertMismatchValueType() {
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

    /** FT-019：bean→bean 就地写，严格匹配被 converter 覆盖 */
    @Test
    void copyInto_withRegistry_shouldOverrideStrictMatchFields() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        origin.setAge(150);
        origin.setEnabled(true);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");
        target.setAge(18);
        target.setEnabled(false);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, s -> s.toUpperCase()))
                .register(Converter.of(Integer.class, Integer.class, v -> v > 100 ? 0 : v));

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals("ALICE", copied.getName());
        assertEquals(0, copied.getAge());
        assertEquals(true, copied.getEnabled());
    }

    /** FT-020：bean→record 重建，类型 mismatch converter 救回 */
    @Test
    void copyToRecordClass_withRegistry_shouldConvertMismatchValueType() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("bob");
        origin.setValue("99");

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, Integer.class, Integer::parseInt));

        final MismatchRecordTargetEntity copied = BeanCopier.copy(origin, MismatchRecordTargetEntity.class, registry);

        assertNotNull(copied);
        assertEquals("bob", copied.name());
        assertEquals(99, copied.value());
    }

    /** FT-021：bean→record 重建，getter 返回 null 被 converter 处理 */
    @Test
    void copyToRecordClass_withRegistry_nullGetter_shouldCallConverter() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName(null);
        origin.setAge(30);

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, s -> s == null ? "" : s));

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class, registry);

        assertNotNull(copied);
        // 重建路径：getter 返回 null 时 converter 仍被调用，null → "" 填充
        assertEquals("", copied.name());
        assertEquals(30, copied.age());
        assertNull(copied.city());
    }

    /** FT-022：bean→bean 创建入口（Class 参数）带 registry */
    @Test
    void copyToBeanClass_withRegistry_shouldCreateAndFillInstance() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName(" alice ");
        origin.setAge(150);
        origin.setEnabled(true);
        final TargetBeanEntity previous = new TargetBeanEntity();

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::trim))
                .register(Converter.of(Integer.class, Integer.class, v -> v > 100 ? 0 : v));

        final TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class, registry);

        assertNotNull(copied);
        assertNotSame(previous, copied);
        assertEquals("alice", copied.getName());
        assertEquals(0, copied.getAge());
        assertEquals(true, copied.getEnabled());
        assertNull(copied.getNote());
    }

    /** FT-023：registry 为空退化为严格匹配快路径 */
    @Test
    void copyInto_withEmptyRegistry_shouldDegradeToStrictMatch() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("42");
        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        final MismatchValueTargetEntity copied = BeanCopier.copyInto(origin, target, ConverterRegistry.empty());

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        // 空 registry → 退化为严格匹配快路径 → mismatch 跳过 → 保持原值
        assertEquals(50, copied.getValue());
    }

    /** FT-024：registry 为 null 退化为严格匹配快路径 */
    @Test
    void copyInto_withNullRegistry_shouldDegradeToStrictMatch() {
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

    /** FT-025：Registry 链式注册多个 converter 均生效 */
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
                .register(Converter.of(Integer.class, Integer.class, v -> v > 100 ? 0 : v));

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
        assertEquals(0, copied.getAge());
        assertEquals(true, copied.getEnabled());
    }

    /** FT-026：Registry 同 key 后者覆盖前者（幂等） */
    @Test
    void registry_sameKeyRegisterTwice_latterOverwritesFormer() {
        final MismatchValueSourceEntity origin = new MismatchValueSourceEntity();
        origin.setName("alice");
        origin.setValue("100");
        final MismatchValueTargetEntity target = new MismatchValueTargetEntity();
        target.setName("old");
        target.setValue(50);

        // c1: parseInt 后 +1；c2: 纯 parseInt（后者覆盖前者）
        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, Integer.class, v -> Integer.parseInt(v) + 1))
                .register(Converter.of(String.class, Integer.class, Integer::parseInt));

        final MismatchValueTargetEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        // 后者 c2 生效："100"→100，不是 101
        assertEquals(100, copied.getValue());
    }

    /** FT-027：同一类型对，先无 registry 再有 registry 调用，共享缓存条目 */
    @Test
    void sameTypePair_mixedRegistryCalls_shouldShareCacheAndBehaveCorrectly() {
        final SourceBeanEntity origin1 = new SourceBeanEntity();
        origin1.setName("first");
        origin1.setAge(1);
        final TargetBeanEntity target1 = new TargetBeanEntity();

        final SourceBeanEntity origin2 = new SourceBeanEntity();
        origin2.setName("second");
        origin2.setAge(2);
        final TargetBeanEntity target2 = new TargetBeanEntity();

        final SourceBeanEntity origin3 = new SourceBeanEntity();
        origin3.setName("third");
        origin3.setAge(3);
        final TargetBeanEntity target3 = new TargetBeanEntity();

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, s -> s.toUpperCase()));

        // ① 无 registry → 严格匹配
        BeanCopier.copyInto(origin1, target1);
        assertEquals("first", target1.getName());

        // ② 有 registry → converter 生效
        BeanCopier.copyInto(origin2, target2, registry);
        assertEquals("SECOND", target2.getName());

        // ③ 再回无 registry → 再次严格匹配
        BeanCopier.copyInto(origin3, target3);
        assertEquals("third", target3.getName());
    }

    /** FT-028：就地写路径 getter 返回 null + converter 存在，跳过 converter（null 不覆盖契约优先） */
    @Test
    void copyInto_withRegistry_nullGetter_shouldSkipConverter() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName(null);
        origin.setAge(25);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");
        target.setAge(18);

        // 与 FT-021 重建路径同一 converter（null→""），但就地写应该跳过
        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, s -> s == null ? "" : s));

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target, registry);

        assertSame(target, copied);
        // 就地写：getter 返回 null 时跳过 converter，保持 "old"
        assertEquals("old", copied.getName());
        // 未注册对应 converter 的非 null 字段按严格匹配复制
        assertEquals(25, copied.getAge());
    }

    /** FT-029：record→record 重建 + converter 路径 */
    @Test
    void copyRecordToRecord_withRegistry_shouldConvertMismatchValueType() {
        final SourceRecordEntity origin = new SourceRecordEntity(" alice ", 42, true, "extra");

        final ConverterRegistry registry = new ConverterRegistry()
                .register(Converter.of(String.class, String.class, String::trim));

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class, registry);

        assertNotNull(copied);
        assertNotSame(origin, copied);
        assertEquals("alice", copied.name());
        assertEquals(42, copied.age());
        assertNull(copied.city());
    }

    /** FT-030：Boolean 包装类型的 isXxx 计入 getter 并参与配对 */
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

    /** FT-031：来源仅 getXxx 前缀的 boolean getter 按 get 兜底配对 */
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
}
