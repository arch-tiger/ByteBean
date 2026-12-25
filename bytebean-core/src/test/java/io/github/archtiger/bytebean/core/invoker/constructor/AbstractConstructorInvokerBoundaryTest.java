package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorAllTypesEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorErrorEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOuterEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorThrowingEntity;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 构造器极端边界镜像测试的共用用例集合（EB-001 ~ EB-018、EB-036 ~ EB-038）。
 * <p>
 * EB-029 ~ EB-035 由聚合层边界测试承载。
 */
abstract class AbstractConstructorInvokerBoundaryTest {

    private ConstructorInvoker invoker;

    @BeforeEach
    void setUp() {
        invoker = invokerFor(ConstructorAllTypesEntity.class);
        assertNotNull(invoker, "夹具 A 的基础 invoker 应构建成功");
    }

    /** 由镜像文件提供本路径的基础 invoker 构建方式。 */
    protected abstract ConstructorInvoker invokerFor(Class<?> targetClass);

 /** 由镜像文件按明列的路径差异断言非法索引。 */
    protected abstract void assertInvalidIndexRejected(int index, Executable invocation);

    /** 引用类型不兼容：两路径均抛 ClassCastException（0.6.0 收敛）。 */
    protected final void assertTypeMismatchRejected(Executable invocation) {
        assertThrows(ClassCastException.class, invocation);
    }

    /** 基本类型参数为 null：两路径均抛 NullPointerException（0.6.0 收敛）。 */
    protected final void assertPrimitiveNullRejected(Executable invocation) {
        assertThrows(NullPointerException.class, invocation);
    }

    private static int testEntityIndexOf(Class<?>... paramTypes) {
        Optional<ConstructorAccessors> holder = ConstructorAccessors.of(ConstructorAllTypesEntity.class);
        assertFalse(holder.isEmpty());
        return holder.orElseThrow().indexOfParams(paramTypes);
    }

    private static int constructorIndexOf(Class<?> targetClass, Class<?>... paramTypes) {
        Optional<ConstructorAccessors> holder = ConstructorAccessors.of(targetClass);
        if (holder.isEmpty()) {
            return -1;
        }
        return holder.orElseThrow().indexOfParams(paramTypes);
    }

    private ConstructorAllTypesEntity newEntity(int index, Object... args) {
        Object instance = assertDoesNotThrow(() -> invoker.newInstance(index, args));
        return (ConstructorAllTypesEntity) instance;
    }

    /**
     * EB-001：索引 -1 被拦截。
     */
    @Test
    void eb001_negativeIndexRejected() {
        assertInvalidIndexRejected(-1, () -> invoker.newInstance(-1, 10));
    }

    /**
     * EB-002：索引等于构造器总数被拦截。
     */
    @Test
    void eb002_indexEqualsConstructorCountRejected() {
        int count = ConstructorAllTypesEntity.class.getDeclaredConstructors().length;
        assertTrue(count > 0);
        assertInvalidIndexRejected(count, () -> invoker.newInstance(count, 10));
    }

    /**
     * EB-003：Integer.MIN_VALUE 索引被拦截。
     */
    @Test
    void eb003_minIntIndexRejected() {
        assertInvalidIndexRejected(Integer.MIN_VALUE, () -> invoker.newInstance(Integer.MIN_VALUE, 10));
    }

    /**
     * EB-004：Integer.MAX_VALUE 索引被拦截。
     */
    @Test
    void eb004_maxIntIndexRejected() {
        assertInvalidIndexRejected(Integer.MAX_VALUE, () -> invoker.newInstance(Integer.MAX_VALUE, 10));
    }

    /**
     * EB-005：非法索引抛 IllegalArgumentException 而不是 IndexOutOfBoundsException。
     */
    @Test
    void eb005_rejectionIsNotIndexOutOfBoundsException() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> invoker.newInstance(-1, 10));
        assertFalse(IndexOutOfBoundsException.class.isInstance(e));
    }

    /**
     * EB-006：非法索引消息形如 {@code Invalid constructor index: <index>}。
     */
    @Test
    void eb006_rejectionMessageContainsIndex() {
        assertInvalidIndexRejected(-7, () -> invoker.newInstance(-7, 10));
    }

    /**
     * EB-007：向 int 参数传 String 按路径差异被拦截。
     */
    @Test
    void eb007_stringValueForIntParameterRejected() {
        assertTypeMismatchRejected(() -> invoker.newInstance(testEntityIndexOf(int.class), "abc"));
    }

    /**
     * EB-008：向 int 参数传 Long 不做拓宽，按路径差异被拦截。
     */
    @Test
    void eb008_longValueForIntParameterRejectedWithoutWidening() {
        assertTypeMismatchRejected(() -> invoker.newInstance(testEntityIndexOf(int.class), 100L));
    }

    /**
     * EB-009：(int, long) 构造器少传参数自然抛错（AALOAD 越界），不要求统一异常类型。
     */
    @Test
    void eb009_insufficientArgumentsRejected() {
        assertThrows(RuntimeException.class,
                () -> invoker.newInstance(testEntityIndexOf(int.class, long.class), 10));
    }

    /**
     * EB-010：(int) 构造器多传参数——句柄路径 asSpreader 严格校验抛错；字节码路径静默忽略多余参数。
     * 不做显式校验，两条路径行为以自然抛错为准。
     */
    @Test
    void eb010_excessArgumentsRejected() {
        int intIndex = testEntityIndexOf(int.class);
        try {
            // 单参构造器传两个参数
            Object result = invoker.newInstance(intIndex, 10, 20);
            assertEquals(10, ((ConstructorAllTypesEntity) result).getIntValue());
        } catch (RuntimeException expected) {
            // 句柄路径 asSpreader 严格校验，多传抛 IAE——属于合法自然行为
        }
    }

    /**
     * EB-011：向 String 参数传 Integer 按路径差异被拦截。
     */
    @Test
    void eb011_incompatibleValueForStringParameterRejected() {
        assertTypeMismatchRejected(() -> invoker.newInstance(testEntityIndexOf(String.class), 123));
    }

    /**
     * EB-012：向 Integer 参数传 String 按路径差异被拦截。
     */
    @Test
    void eb012_stringValueForIntegerParameterRejected() {
        assertTypeMismatchRejected(() -> invoker.newInstance(testEntityIndexOf(Integer.class), "abc"));
    }

    /**
     * EB-013：int 与 Integer 各有独立索引，互不混用。
     */
    @Test
    void eb013_primitiveAndWrapperParameterTypesNotInterchangeable() {
        int intIndex = testEntityIndexOf(int.class);
        int integerIndex = testEntityIndexOf(Integer.class);
        assertTrue(intIndex >= 0 && integerIndex >= 0);
        assertFalse(intIndex == integerIndex);
    }

    /**
     * EB-014：无参构造器不读取 args，传 null 数组仍成功（无参索引按视图位置取得）。
     */
    @Test
    void eb014_nullArgsArrayIgnoredByNoArgConstructor() {
        int noArg = testEntityIndexOf(new Class<?>[0]);
        Object instance = assertDoesNotThrow(() -> invoker.newInstance(noArg, (Object[]) null));
        assertTrue(instance instanceof ConstructorAllTypesEntity);
    }

    /**
     * EB-038：有参构造器传 null 实参数组，两路径均抛 NullPointerException（D6 已统一）。
     */
    @Test
    void eb038_nullArgsArrayForParameterizedConstructorRejected() {
        assertThrows(NullPointerException.class,
                () -> invoker.newInstance(testEntityIndexOf(int.class), (Object[]) null));
    }

    /**
     * EB-015：基本类型参数传 null，两路径均抛 NullPointerException。
     */
    @Test
    void eb015_nullForPrimitiveParameterRejected() {
        assertPrimitiveNullRejected(() -> invoker.newInstance(testEntityIndexOf(int.class),
                new Object[]{null}));
    }

    /**
     * EB-016：String 参数传 null 成功，字段为 null。
     */
    @Test
    void eb016_nullAcceptedForStringParameter() {
        assertNull(newEntity(testEntityIndexOf(String.class), (String) null).getStringValue());
    }

    /**
     * EB-017：Integer 参数传 null 成功，字段为 null。
     */
    @Test
    void eb017_nullAcceptedForIntegerParameter() {
        assertNull(newEntity(testEntityIndexOf(Integer.class), (Integer) null).getIntegerValue());
    }

    /**
     * EB-018：非静态内部类构造器多传外部实例可创建，漏传外部实例被自然拦截（CHECKCAST 失败）。
     */
    @Test
    void eb018_innerClassConstructorNeedsOuterInstance() {
        Class<?> innerClass = ConstructorOuterEntity.ConstructorInnerEntity.class;
        int index = constructorIndexOf(innerClass, ConstructorOuterEntity.class, int.class);
        assertTrue(index >= 0, "内部类构造器应可索引");

        ConstructorInvoker innerInvoker = invokerFor(innerClass);
        assertNotNull(innerInvoker);
        Object outer = new ConstructorOuterEntity(1);
        Object instance = innerInvoker.newInstance(index, outer, 7);
        assertEquals(7, ((ConstructorOuterEntity.ConstructorInnerEntity) instance).getInnerValue());
        // 漏传外部实例：args[0]=7 被 CHECKCAST 为外部类型，自然抛错
        assertThrows(RuntimeException.class, () -> innerInvoker.newInstance(index, 7));
    }

    /**
     * EB-019：int 极值精确传递。
     */
    @Test
    void eb019_intExtremeValuesPassedExactly() {
        int index = testEntityIndexOf(int.class);
        for (int value : new int[]{Integer.MIN_VALUE, Integer.MAX_VALUE, 0, -1, 1}) {
            assertEquals(value, newEntity(index, value).getIntValue());
        }
    }

    /**
     * EB-020：long 极值精确传递。
     */
    @Test
    void eb020_longExtremeValuesPassedExactly() {
        int index = testEntityIndexOf(long.class);
        assertEquals(Long.MIN_VALUE, newEntity(index, Long.MIN_VALUE).getLongValue());
        assertEquals(Long.MAX_VALUE, newEntity(index, Long.MAX_VALUE).getLongValue());
    }

    /**
     * EB-021：float 特殊值按 Float.compare 语义一致，含正负零区分。
     */
    @Test
    void eb021_floatSpecialValuesPassedExactly() {
        int index = testEntityIndexOf(float.class);
        for (float value : new float[]{Float.MIN_VALUE, Float.MAX_VALUE, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NaN, 0.0f, -0.0f}) {
            assertEquals(0, Float.compare(value, newEntity(index, value).getFloatValue()));
        }
        assertTrue(Float.compare(0.0f, newEntity(index, -0.0f).getFloatValue()) > 0,
                "-0.0f 与 0.0f 应可区分");
    }

    /**
     * EB-022：double 特殊值按 Double.compare 语义一致，含正负零区分。
     */
    @Test
    void eb022_doubleSpecialValuesPassedExactly() {
        int index = testEntityIndexOf(double.class);
        for (double value : new double[]{Double.MIN_VALUE, Double.MAX_VALUE, Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY, Double.NaN, 0.0, -0.0}) {
            assertEquals(0, Double.compare(value, newEntity(index, value).getDoubleValue()));
        }
        assertTrue(Double.compare(0.0, newEntity(index, -0.0).getDoubleValue()) > 0,
                "-0.0 与 0.0 应可区分");
    }

    /**
     * EB-023：boolean 两态精确传递。
     */
    @Test
    void eb023_booleanBothStatesPassedExactly() {
        int index = testEntityIndexOf(boolean.class);
        assertTrue(newEntity(index, true).isBooleanValue());
        assertFalse(newEntity(index, false).isBooleanValue());
    }

    /**
     * EB-024：byte 边界精确传递。
     */
    @Test
    void eb024_byteBoundariesPassedExactly() {
        int index = testEntityIndexOf(byte.class);
        for (byte value : new byte[]{Byte.MIN_VALUE, Byte.MAX_VALUE, (byte) 0, (byte) -1}) {
            assertEquals(value, newEntity(index, value).getByteValue());
        }
    }

    /**
     * EB-025：short 边界精确传递。
     */
    @Test
    void eb025_shortBoundariesPassedExactly() {
        int index = testEntityIndexOf(short.class);
        assertEquals(Short.MIN_VALUE, newEntity(index, Short.MIN_VALUE).getShortValue());
        assertEquals(Short.MAX_VALUE, newEntity(index, Short.MAX_VALUE).getShortValue());
    }

    /**
     * EB-026：char 边界与 Unicode 值精确传递。
     */
    @Test
    void eb026_charBoundariesAndUnicodePassedExactly() {
        int index = testEntityIndexOf(char.class);
        for (char value : new char[]{Character.MIN_VALUE, Character.MAX_VALUE, '\u0000', '中', '\uFFFF'}) {
            assertEquals(value, newEntity(index, value).getCharValue());
        }
    }

    /**
     * EB-027：String 特殊值无转义精确传递。
     */
    @Test
    void eb027_stringSpecialValuesPassedExactly() {
        int index = testEntityIndexOf(String.class);
        for (String value : new String[]{"", " ", "\n", "\t", "\\", "\"", "null", "中文"}) {
            assertEquals(value, newEntity(index, value).getStringValue());
        }
    }

    /**
     * EB-028：8 参构造器各类型极值组合全部精确一致。
     */
    @Test
    void eb028_eightArgExtremeValueCombinationPassedExactly() {
        int index = testEntityIndexOf(byte.class, short.class, int.class, long.class,
                float.class, double.class, boolean.class, char.class);
        ConstructorAllTypesEntity entity = newEntity(index, Byte.MIN_VALUE, Short.MAX_VALUE,
                Integer.MIN_VALUE, Long.MAX_VALUE, Float.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
                false, '\uFFFF');
        assertEquals(Byte.MIN_VALUE, entity.getByteValue());
        assertEquals(Short.MAX_VALUE, entity.getShortValue());
        assertEquals(Integer.MIN_VALUE, entity.getIntValue());
        assertEquals(Long.MAX_VALUE, entity.getLongValue());
        assertEquals(0, Float.compare(Float.NEGATIVE_INFINITY, entity.getFloatValue()));
        assertEquals(0, Double.compare(Double.POSITIVE_INFINITY, entity.getDoubleValue()));
        assertFalse(entity.isBooleanValue());
        assertEquals('\uFFFF', entity.getCharValue());
    }

    /**
     * EB-036：构造器自身抛出的运行时异常原样透出，带参与零参入口均不包装。
     */
    @Test
    void eb036_constructorThrownRuntimeExceptionRethrown() {
        ConstructorInvoker throwingInvoker = invokerFor(ConstructorThrowingEntity.class);
        assertNotNull(throwingInvoker);
        int index = constructorIndexOf(ConstructorThrowingEntity.class, int.class);
        assertTrue(index >= 0);

        IllegalStateException withArg = assertThrows(IllegalStateException.class,
                () -> throwingInvoker.newInstance(index, 1));
        assertEquals(ConstructorThrowingEntity.MESSAGE, withArg.getMessage());
        assertNull(withArg.getCause());

        IllegalStateException noArg = assertThrows(IllegalStateException.class,
                () -> throwingInvoker.newInstance());
        assertEquals(ConstructorThrowingEntity.MESSAGE, noArg.getMessage());
        assertNull(noArg.getCause());
    }

    /**
     * EB-037：构造器自身抛出的 Error 原样透出，不被转成运行时异常。
     */
    @Test
    void eb037_constructorThrownErrorRethrown() {
        ConstructorInvoker errorInvoker = invokerFor(ConstructorErrorEntity.class);
        assertNotNull(errorInvoker);
        int index = constructorIndexOf(ConstructorErrorEntity.class, int.class);
        assertTrue(index >= 0);

        AssertionError error = assertThrows(AssertionError.class,
                () -> errorInvoker.newInstance(index, 1));
        assertEquals(ConstructorErrorEntity.MESSAGE, error.getMessage());
    }
}
