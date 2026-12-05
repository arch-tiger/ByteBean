package com.github.archtiger.bytebean.extensions.copier;

import com.github.archtiger.bytebean.extensions.fixtures.entity.GetterlessSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.ExtendedNameEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.CovariantDataTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.IntValueSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.NoSetterTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.OverloadedGetterSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.OverloadedSetterTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.PrimitiveRecordTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.RecordTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.SourceBeanEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.StaticAccessorSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.TargetBeanEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.UnmatchedSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.WideCtorRecordTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.WrapperIsGetterSourceEntity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BeanCopier 极端边界测试（EB-001 ~ EB-013）。
 * <p>
 * 用例定义见 docs/extensions/测试用例/BeanCopier测试用例.md。
 */
class BeanCopierBoundaryTest {

    /** EB-001 */
    @Test
    void copy_withNullOrigin_shouldThrowNpeAndKeepTargetUntouched() {
        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");

        final NullPointerException exception =
                assertThrows(NullPointerException.class, () -> BeanCopier.copy(null, target));
        assertTrue(exception.getMessage().contains("origin"));
        assertEquals("old", target.getName());
    }

    /** EB-002 */
    @Test
    void copy_withNullTarget_shouldThrowNpe() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final NullPointerException exception =
                assertThrows(NullPointerException.class, () -> BeanCopier.copy(origin, null));
        assertTrue(exception.getMessage().contains("target"));
    }

    /** EB-003 */
    @Test
    void beanToBean_withGetterlessSource_shouldKeepTargetUntouched() {
        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("keep");

        final TargetBeanEntity copied = BeanCopier.copy(new GetterlessSourceEntity(), target);

        assertSame(target, copied);
        assertEquals("keep", copied.getName());
    }

    /** EB-004 */
    @Test
    void beanToBean_withSetterlessTarget_shouldKeepTargetUntouched() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final NoSetterTargetEntity target = new NoSetterTargetEntity();

        final NoSetterTargetEntity copied = BeanCopier.copy(origin, target);

        assertSame(target, copied);
        assertEquals("keep", copied.getTitle());
    }

    /** EB-005：重建时 primitive 组件收到 null，异常类型以实测回填 */
    @Test
    void beanToRecord_withMissingPrimitiveComponentValue_shouldThrowOnRebuild() {
        final PrimitiveRecordTargetEntity target = new PrimitiveRecordTargetEntity(1);

        assertThrows(NullPointerException.class,
                () -> BeanCopier.copy(new GetterlessSourceEntity(), target));
    }

    /** EB-006 */
    @Test
    void beanToRecord_withFullyUnmatchedSource_shouldRebuildAllNullRecord() {
        final UnmatchedSourceEntity origin = new UnmatchedSourceEntity();
        origin.setLabel("only-label");

        final RecordTargetEntity target = new RecordTargetEntity("old", 30, "sh");

        final RecordTargetEntity copied = BeanCopier.copy(origin, target);

        assertNotSame(target, copied);
        assertNull(copied.name());
        assertNull(copied.age());
        assertNull(copied.city());
    }

    /** EB-007：修复项，重构前同名重载会使 toMap 抛 IllegalStateException */
    @Test
    void beanToBean_withOverloadedGetter_shouldCopyWithoutException() {
        final OverloadedGetterSourceEntity origin = new OverloadedGetterSourceEntity();
        origin.setAge(33);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setAge(1);

        final TargetBeanEntity copied = BeanCopier.copy(origin, target);

        assertSame(target, copied);
        assertEquals(33, copied.getAge());
    }

    /** EB-008：修复项，setter 同名多参重载不应影响单参配对 */
    @Test
    void beanToBean_withOverloadedSetter_shouldPairSingleArgSetter() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final OverloadedSetterTargetEntity target = new OverloadedSetterTargetEntity();
        target.setName("old");

        final OverloadedSetterTargetEntity copied = BeanCopier.copy(origin, target);

        assertSame(target, copied);
        assertEquals("alice", copied.getName());
    }

    /** EB-009 */
    @Test
    void beanToBean_withBooleanWrapperIsGetter_shouldNotTreatItAsGetter() {
        final WrapperIsGetterSourceEntity origin = new WrapperIsGetterSourceEntity();
        origin.setName("alice");
        origin.setEnabled(true);

        final TargetBeanEntity target = new TargetBeanEntity();
        target.setEnabled(false);

        final TargetBeanEntity copied = BeanCopier.copy(origin, target);

        assertEquals("alice", copied.getName());
        assertEquals(false, copied.getEnabled());
    }

    /** EB-010：父子协变返回值同名 getter，子类声明优先 */
    @Test
    void beanToBean_withCovariantGetter_shouldPreferSubclassDeclaration() {
        final ExtendedNameEntity origin = new ExtendedNameEntity();
        origin.setData("child-data");

        final CovariantDataTargetEntity target = new CovariantDataTargetEntity();
        target.setData("old");

        final CovariantDataTargetEntity copied = BeanCopier.copy(origin, target);

        assertSame(target, copied);
        assertEquals("child-data", copied.getData());
    }

    /** EB-011 */
    @Test
    void beanToBean_withStaticAccessorsOnly_shouldSkipThem() {
        final TargetBeanEntity target = new TargetBeanEntity();
        target.setName("old");

        final TargetBeanEntity copied = BeanCopier.copy(new StaticAccessorSourceEntity(), target);

        assertSame(target, copied);
        assertEquals("old", copied.getName());
    }

    /** EB-012：修复项，重建应走规范构造器而非参数最多的 public 构造器 */
    @Test
    void beanToRecord_withWiderExtraConstructor_shouldStillUseCanonicalConstructor() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("canonical");

        final WideCtorRecordTargetEntity target = new WideCtorRecordTargetEntity("old", 99);

        final WideCtorRecordTargetEntity copied = BeanCopier.copy(origin, target);

        assertNotSame(target, copied);
        assertEquals("canonical", copied.name());
    }

    /** EB-013 */
    @Test
    void beanToRecord_withPrimitiveComponentMatched_shouldRebuildSuccessfully() {
        final IntValueSourceEntity origin = new IntValueSourceEntity();
        origin.setValue(42);

        final PrimitiveRecordTargetEntity target = new PrimitiveRecordTargetEntity(1);

        final PrimitiveRecordTargetEntity copied = BeanCopier.copy(origin, target);

        assertNotSame(target, copied);
        assertEquals(42, copied.value());
    }
}
