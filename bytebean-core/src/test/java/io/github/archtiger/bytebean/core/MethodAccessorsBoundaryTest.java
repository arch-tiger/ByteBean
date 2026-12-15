package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.method.BusinessBoomError;
import io.github.archtiger.bytebean.core.fixtures.method.BusinessBoomException;
import io.github.archtiger.bytebean.core.fixtures.method.BusinessCheckedException;
import io.github.archtiger.bytebean.core.fixtures.method.ExplodingVariantsEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MethodAccessors} 极端边界测试（EB-001 ~ EB-011、EB-048、EB-050、EB-051）。
 * <p>
 * 用例依据 {@code docs/core/测试用例/MethodAccessors测试用例.md} 与
 * {@code docs/core/测试用例/MethodInvoker测试用例.md} 的聚合层边界章节。
 */
class MethodAccessorsBoundaryTest {

    /** EB-001：统一索引为 -1 时全部调用入口抛 IllegalArgumentException。 */
    @Test
    void eb001AllInvokeEntriesRejectNegativeIndex() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        MethodEntity entity = new MethodEntity();
        assertIllegalIndex(() -> accessors.invoke(-1, entity));
        assertIllegalIndex(() -> accessors.invoke(-1, entity, new Object[]{}));
        assertIllegalIndex(() -> accessors.invoke1(-1, entity, 1));
        assertIllegalIndex(() -> accessors.invoke2(-1, entity, 1, 2));
        assertIllegalIndex(() -> accessors.invoke3(-1, entity, 1, 2, 3));
        assertIllegalIndex(() -> accessors.invoke4(-1, entity, 1, 2, 3, 4));
        assertIllegalIndex(() -> accessors.invoke5(-1, entity, 1, 2, 3, 4, 5));
        assertIllegalIndex(() -> accessors.intInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.longInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.floatInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.doubleInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.booleanInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.byteInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.shortInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.charInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.invokeInt1(-1, entity, 1));
        assertIllegalIndex(() -> accessors.invokeLong1(-1, entity, 1L));
        assertIllegalIndex(() -> accessors.invokeFloat1(-1, entity, 1.0f));
        assertIllegalIndex(() -> accessors.invokeDouble1(-1, entity, 1.0));
        assertIllegalIndex(() -> accessors.invokeBoolean1(-1, entity, true));
        assertIllegalIndex(() -> accessors.invokeByte1(-1, entity, (byte) 1));
        assertIllegalIndex(() -> accessors.invokeShort1(-1, entity, (short) 1));
        assertIllegalIndex(() -> accessors.invokeChar1(-1, entity, 'A'));
    }

    /** EB-002：统一索引等于方法总数时抛 IllegalArgumentException，不是数组越界。 */
    @Test
    void eb002IndexEqualsMethodCount() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        int outOfRange = MethodGroup.of(MethodEntity.class).methodAllList().size();
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> accessors.invoke(outOfRange, new MethodEntity()));
        assertFalse(ArrayIndexOutOfBoundsException.class.isInstance(error));
    }

    /** EB-003：参数类型数组为 null 时抛 NullPointerException。 */
    @Test
    void eb003NullParamTypeArrayThrowsNpe() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        assertThrows(NullPointerException.class,
                () -> accessors.indexOfNameAndParams("getInt", (Class<?>[]) null));
    }

    /** EB-004：方法名为 null 抛 NPE，空串返回 -1。 */
    @Test
    void eb004NullMethodNameThrowsNpeEmptyNameReturnsMinusOne() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.indexOfNameAndParams((String) null));
        assertEquals(-1, accessors.indexOfNameAndParams(""));
    }

    /** EB-005：of(null) / of(primitive) / of(array) 按约定拒绝。 */
    @Test
    void eb005UnsupportedTargetClassRejected() {
        assertThrows(NullPointerException.class, () -> MethodAccessors.of(null));
        assertThrows(IllegalArgumentException.class, () -> MethodAccessors.of(int.class));
        assertThrows(IllegalArgumentException.class, () -> MethodAccessors.of(String[].class));
    }

    /** EB-006：indexOfMethod(null) 抛 NullPointerException。 */
    @Test
    void eb006NullReflectMethodThrowsNpe() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.indexOfMethod((Method) null));
    }

    /** EB-007：空实例被拒绝，引用类型传 null 按方法语义处理后仍可正常调用。 */
    @Test
    void eb007NullInstanceAndNullArgumentHandling() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        int noArgIndex = accessors.indexOfNameAndParams("voidMethod");
        assertThrows(NullPointerException.class, () -> accessors.invoke(noArgIndex, null));

        MethodEntity entity = new MethodEntity();
        int setStringIndex = accessors.indexOfNameAndParams("setString", String.class);
        assertDoesNotThrow(() -> accessors.invoke(setStringIndex, entity, (Object) null));
        int getStringIndex = accessors.indexOfNameAndParams("getString");
        assertNull(accessors.invoke(getStringIndex, entity));

        accessors.invoke(setStringIndex, entity, "ok");
        assertEquals("ok", accessors.invoke(getStringIndex, entity));
    }

    /** EB-008：按名查询名称为 null 抛 NPE，空串与大小写不符均返回 -1。 */
    @Test
    void eb008IndexOfNameNullAndMiss() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        NullPointerException error = assertThrows(NullPointerException.class,
                () -> accessors.indexOfName(null));
        assertEquals("methodName must not be null", error.getMessage());
        assertEquals(-1, accessors.indexOfName(""));
        assertEquals(-1, accessors.indexOfName("GETINT"));
    }

    /** EB-009：反查索引 -1 与 N 均抛 IAE，消息为统一前缀且不是数组越界。 */
    @Test
    void eb009MemberNameOfOutOfRange() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        int methodCount = MethodGroup.of(MethodEntity.class).methodAllList().size();

        IllegalArgumentException negative = assertThrows(IllegalArgumentException.class,
                () -> accessors.memberNameOf(-1));
        IllegalArgumentException overflow = assertThrows(IllegalArgumentException.class,
                () -> accessors.memberNameOf(methodCount));
        assertFalse(ArrayIndexOutOfBoundsException.class.isInstance(negative));
        assertFalse(ArrayIndexOutOfBoundsException.class.isInstance(overflow));
        assertEquals("Invalid method index: -1", negative.getMessage());
        assertEquals("Invalid method index: " + methodCount, overflow.getMessage());
    }

    /** EB-048：方法名为 null 抛 NPE，空串按未命中返回 -1。 */
    @Test
    void eb048NullNameAndEmptyNameQuery() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.indexOfNameAndParams((String) null));
        assertEquals(-1, accessors.indexOfNameAndParams(""));
    }

    /** EB-050：参数类型数组为 null 抛 NPE。 */
    @Test
    void eb050NullParameterTypeArrayQuery() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        assertThrows(NullPointerException.class,
                () -> accessors.indexOfNameAndParams("getInt", (Class<?>[]) null));
    }

    /** EB-051：统一索引 -1 与 N 均抛 IAE，消息含索引且不是数组越界。 */
    @Test
    void eb051AggregateIndexOutOfRange() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        int methodCount = MethodGroup.of(MethodEntity.class).methodAllList().size();
        assertIllegalIndex(() -> accessors.invoke(-1, new MethodEntity()));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> accessors.invoke(methodCount, new MethodEntity()));
        assertFalse(ArrayIndexOutOfBoundsException.class.isInstance(error));
        assertTrue(error.getMessage() != null && error.getMessage().contains(Integer.toString(methodCount)));
    }

    /**
     * EB-010：目标方法抛出的运行时异常与 Error 经聚合层均原样透出，不被包装。
     */
    @Test
    void eb010RuntimeExceptionAndErrorPropagateUnchanged() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(ExplodingVariantsEntity.class).value());
        ExplodingVariantsEntity entity = new ExplodingVariantsEntity();

        BusinessBoomException runtime = assertThrows(BusinessBoomException.class,
                () -> accessors.invoke(accessors.indexOfNameAndParams("boomRuntime"), entity));
        assertEquals("runtime-boom", runtime.getMessage());
        assertNull(runtime.getCause());

        BusinessBoomError error = assertThrows(BusinessBoomError.class,
                () -> accessors.invoke(accessors.indexOfNameAndParams("boomError"), entity));
        assertEquals("error-boom", error.getMessage());
        assertNull(error.getCause());
    }

    /**
     * EB-011：受检异常经聚合层原样透出，与夹具暴露的实例同一，类型、消息与原因链不变。
     */
    @Test
    void eb011CheckedExceptionPropagatesUnchanged() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(ExplodingVariantsEntity.class).value());
        ExplodingVariantsEntity entity = new ExplodingVariantsEntity();
        BusinessCheckedException thrown = assertThrows(BusinessCheckedException.class,
                () -> accessors.invoke(accessors.indexOfNameAndParams("boomChecked"), entity));
        assertSame(entity.checkedInstance(), thrown);
        assertEquals("checked-boom", thrown.getMessage());
        assertNull(thrown.getCause());
    }

    /**
     * 统一索引越界异常须为 IllegalArgumentException 且消息包含索引值。
     *
     * @param action 触发越界的调用
     */
    private static void assertIllegalIndex(Runnable action) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, action::run);
        assertTrue(error.getMessage() != null && error.getMessage().contains("-1"));
    }
}
