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
import com.github.archtiger.bytebean.extensions.fixtures.entity.AbstractBeanTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.BoxedValueSourceEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.EmptyRecordTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.EnumBeanTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.HiddenFieldChildEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.PrivateNoArgCtorBeanEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.PrimitiveSetterTargetEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.PublicArgsOnlyBeanEntity;
import com.github.archtiger.bytebean.extensions.fixtures.entity.SetterInterfaceTarget;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    /** EB-005：重建时 primitive 组件收到 null，异常类型以实测回填 */
    @Test
    void beanToRecord_withMissingPrimitiveComponentValue_shouldThrowOnRebuild() {
        assertThrows(NullPointerException.class,
                () -> BeanCopier.copy(new GetterlessSourceEntity(), PrimitiveRecordTargetEntity.class));
    }

    /** EB-006 */
    @Test
    void beanToRecord_withFullyUnmatchedSource_shouldRebuildAllNullRecord() {
        final UnmatchedSourceEntity origin = new UnmatchedSourceEntity();
        origin.setLabel("only-label");

        final RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class);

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

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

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

        final OverloadedSetterTargetEntity copied = BeanCopier.copyInto(origin, target);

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

        final TargetBeanEntity copied = BeanCopier.copyInto(origin, target);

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

    /** EB-012：修复项，重建应走规范构造器而非参数最多的 public 构造器 */
    @Test
    void beanToRecord_withWiderExtraConstructor_shouldStillUseCanonicalConstructor() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("canonical");

        final WideCtorRecordTargetEntity copied = BeanCopier.copy(origin, WideCtorRecordTargetEntity.class);

        assertEquals("canonical", copied.name());
    }

    /** EB-013 */
    @Test
    void beanToRecord_withPrimitiveComponentMatched_shouldRebuildSuccessfully() {
        final IntValueSourceEntity origin = new IntValueSourceEntity();
        origin.setValue(42);

        final PrimitiveRecordTargetEntity copied = BeanCopier.copy(origin, PrimitiveRecordTargetEntity.class);

        assertEquals(42, copied.value());
    }

    // --- 以下为方案 A（Record 目标报错）新增边界测试 ---

    /** EB-014：实例入口传 Record 目标，Fail Fast 抛异常并引导改用 Class 入口 */
    @Test
    void copyInto_withRecordInstanceTarget_shouldThrowIllegalArgumentException() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final RecordTargetEntity recordInstance = new RecordTargetEntity("old", 30, "sh");

        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copyInto(origin, recordInstance));

        // 错误消息必须指明问题（Record 不可变）和修复方向（改用 Class 入口）
        assertTrue(exception.getMessage().contains("Record"));
        assertTrue(exception.getMessage().contains("copy(origin, RecordTargetEntity.class)"));
    }

    /** EB-015：Class 入口传 null Class，抛 NPE */
    @Test
    void copy_withNullTargetClass_shouldThrowNpe() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final NullPointerException exception = assertThrows(NullPointerException.class,
                () -> BeanCopier.copy(origin, (Class<TargetBeanEntity>) null));

        assertTrue(exception.getMessage().contains("targetClass"));
    }

    /** EB-016：Class 入口传 null origin，抛 NPE */
    @Test
    void copy_withNullOriginAndClassTarget_shouldThrowNpe() {
        final NullPointerException exception = assertThrows(NullPointerException.class,
                () -> BeanCopier.copy(null, TargetBeanEntity.class));

        assertTrue(exception.getMessage().contains("origin"));
    }

    /** EB-018：Bean 目标仅有 public 有参构造器，缺少无参构造器 */
    @Test
    void copyToBeanClass_withPublicArgsConstructorOnly_shouldThrowIllegalArgumentException() {
        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(new SourceBeanEntity(), PublicArgsOnlyBeanEntity.class));

        assertTrue(exception.getMessage().contains("no-arg constructor"));
    }

    /** EB-019：abstract 类目标不可实例化 */
    @Test
    void copyToAbstractBeanClass_shouldThrowIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(new SourceBeanEntity(), AbstractBeanTargetEntity.class));
    }

    /** EB-020：interface 目标不可实例化 */
    @Test
    void copyToInterfaceClass_shouldThrowIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(new SourceBeanEntity(), SetterInterfaceTarget.class));
    }

    /** EB-021：enum 目标不可实例化 */
    @Test
    void copyToEnumClass_shouldThrowIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> BeanCopier.copy(new SourceBeanEntity(), EnumBeanTargetEntity.class));
    }

    /** EB-022：包装 getter 与 primitive setter 严格不匹配，不做拆箱 */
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

    /** EB-023：包装 getter 与 primitive Record 组件不匹配，组件传 null 后拆箱失败 */
    @Test
    void copyToRecord_withBoxedGetterForPrimitiveComponent_shouldThrowNpe() {
        final BoxedValueSourceEntity origin = new BoxedValueSourceEntity();
        origin.setValue(7);

        assertThrows(NullPointerException.class,
                () -> BeanCopier.copy(origin, PrimitiveRecordTargetEntity.class));
    }

    /** EB-024：父子同名字段 + 同签名 getter，子类声明优先 */
    @Test
    void copyInto_withHiddenFieldChildGetter_shouldPreferChildDeclaration() {
        final HiddenFieldChildEntity origin = new HiddenFieldChildEntity();
        origin.setData("child");

        final CovariantDataTargetEntity target = new CovariantDataTargetEntity();
        target.setData("old");

        final CovariantDataTargetEntity copied = BeanCopier.copyInto(origin, target);

        assertSame(target, copied);
        assertEquals("child", copied.getData());
    }

    /** EB-025：origin 与 target 为同一实例的自复制 */
    @Test
    void copyInto_withSameOriginAndTarget_shouldReturnSameInstanceWithoutChange() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");
        origin.setEnabled(true);

        final SourceBeanEntity copied = BeanCopier.copyInto(origin, origin);

        assertSame(origin, copied);
        assertEquals("alice", copied.getName());
        assertNull(copied.getAge());
        assertEquals(true, copied.getEnabled());
    }

    /** EB-026：零组件 Record 目标重建 */
    @Test
    void copyToZeroComponentRecord_shouldCreateInstance() {
        final EmptyRecordTargetEntity copied =
                BeanCopier.copy(new SourceBeanEntity(), EmptyRecordTargetEntity.class);

        assertNotNull(copied);
    }

    /** EB-027：Bean 目标仅有 private 无参构造器，可由 core 受控访问创建 */
    @Test
    void copyToBeanClass_withPrivateNoArgConstructorOnly_shouldCreateInstance() {
        final SourceBeanEntity origin = new SourceBeanEntity();
        origin.setName("alice");

        final PrivateNoArgCtorBeanEntity copied =
                BeanCopier.copy(origin, PrivateNoArgCtorBeanEntity.class);

        assertNotNull(copied);
        assertEquals("alice", copied.getName());
    }
}
