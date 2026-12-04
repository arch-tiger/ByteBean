package com.github.archtiger.bytebean.core.invoker.constructor;

import com.github.archtiger.bytebean.core.ConstructorAccessors;
import com.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOuterEntity;
import com.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVarargsEntity;
import com.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import com.github.archtiger.bytebean.core.fixtures.constructor.TestConstructorEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 构造器访问器极端边界测试的抽象基类（镜像测试共用）。
 * <p>
 * 依据 {@code docs/测试用例/ConstructorInvoker测试用例.md} 第二部分（用例编号 {@code EB-xxx}），
 * 本基类承载 {@code EB-001 ~ EB-028} 的用例方法，由字节码路径
 * （{@code ConstructorByteCodeInvokerBoundaryTest}）与 MethodHandle 路径
 * （{@code ConstructorHandleInvokerBoundaryTest}）两个镜像文件分别继承执行，
 * 同一条用例在两文件中编号相同。{@code EB-029 ~ EB-034} 属聚合层职责，
 * 由 {@code ConstructorAccessorsTest} 承载，不落入本基类。
 * <p>
 * <b>异常形态约定：</b>MethodHandle 路径对底层失败统一包装为
 * {@code RuntimeException}（顶层异常），根因位于 cause 链；字节码路径的
 * 拦截异常（ClassCastException / NullPointerException / ArrayIndexOutOfBoundsException）
 * 本身即 {@code RuntimeException} 子类。基类统一断言顶层 {@code RuntimeException}
 * （「被正确拦截、不误成功」），并以 cause 链尽头校验文档约定的根因类型。
 * <p>
 * <b>已知实现差异（用例文档附录 B 已登记）：</b>非法索引在字节码路径抛
 * {@code IllegalArgumentException("Invalid constructor index: <n>")}；MethodHandle
 * 路径由 {@code constructorHandles[index]} 越界被包装为 {@code RuntimeException}，
 * 异常类型与消息与字节码路径不一致（附录 B 明示「落地镜像边界测试时须以实测为准」，
 * 经抽象钩子 {@link #assertInvalidIndexRejected(int, Runnable)} 分别断言）。
 * <p>
 * 完整功能用例见 {@code AbstractConstructorInvokerTest}。
 */
abstract class AbstractConstructorInvokerBoundaryTest {

    /** 被测基础 invoker（夹具 A：TestConstructorEntity，两路径均可构建）。 */
    private ConstructorInvoker invoker;

    /** 夹具 A 无参构造器索引（公共约定 1：无参构造器固定索引 0）。 */
    private static final int NO_ARG_INDEX = 0;

    /**
     * 每个用例前经本路径的基础实现类构建夹具 A 的 invoker。
     */
    @BeforeEach
    void setUp() {
        invoker = invokerFor(TestConstructorEntity.class);
        assertNotNull(invoker, "夹具 A 的基础 invoker 应构建成功");
    }

    // ==================== 钩子与工具方法 ====================

    /**
     * 为目标类构建本路径（字节码 / MethodHandle）的基础 invoker。
     *
     * @param targetClass 目标类
     * @return 本路径基础 invoker
     */
    protected abstract ConstructorInvoker invokerFor(Class<?> targetClass);

    /**
     * 断言非法索引调用被本路径以约定形态拒绝，且异常消息可读、含索引值（EB-001 ~ EB-004、EB-006 用）。
     * <p>
     * 输入：非法索引与触发调用的动作；输出：无（断言失败时抛 AssertionError）。
     * 约束：公共约定 5 要求统一抛 {@code IllegalArgumentException}、消息形如
     * {@code Invalid constructor index: <index>}；MethodHandle 路径当前形态与之一致性
     * 登记在用例文档附录 B（已知差异、待对齐），按附录 B「以实测为准」分别落地。
     *
     * @param index     被传入的非法索引
     * @param invocation 触发非法调用的动作（JUnit Executable，允许抛出任意异常）
     */
    protected abstract void assertInvalidIndexRejected(int index, Executable invocation);

    /**
     * 断言调用被拒绝（抛运行时异常）且异常根因为指定类型。
     * <p>
     * 字节码路径的拦截异常顶层即根因；MethodHandle 路径为 {@code RuntimeException} 包装，
     * 根因位于 cause 链尽头，沿 cause 链追溯到根因后校验类型。
     *
     * @param causeType 期望的根因异常类型
     * @param invocation 触发调用的动作（JUnit Executable，允许抛出任意异常）
     */
    private static void assertRejectedWithCause(Class<? extends Throwable> causeType, Executable invocation) {
        RuntimeException e = assertThrows(RuntimeException.class, invocation, "调用应被拦截并抛运行时异常");
        Throwable root = e;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        assertTrue(causeType.isInstance(root),
                "异常根因应为 " + causeType.getSimpleName() + "，实际 " + root.getClass().getName());
    }

    /**
     * 夹具 A 指定参数类型构造器的索引。
     *
     * @param paramTypes 构造器参数类型列表
     * @return 构造器索引
     */
    private static int testEntityIndexOf(Class<?>... paramTypes) {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);
        return accessors.getConstructorIndex(paramTypes);
    }

    /**
     * 构建夹具 A 指定构造器实例并断言成功，返回实例。
     *
     * @param index 构造器索引
     * @param args  构造器参数
     * @return 夹具 A 实例
     */
    private TestConstructorEntity newTestEntity(int index, Object... args) {
        return (TestConstructorEntity) assertDoesNotThrow(() -> invoker.newInstance(index, args),
                "夹具 A 构造器实例化应成功，index=" + index);
    }

    // ==================== 4.1 非法索引（EB-001 ~ EB-006） ====================

    /**
     * EB-001：索引为 -1 时调用被拒绝。
     * <p>
     * 依据：公共约定 5（统一 IllegalArgumentException，消息含索引值）；
     * MethodHandle 路径形态差异见附录 B 登记口径。
     */
    @Test
    void eb001_negativeIndexRejected() {
        assertInvalidIndexRejected(-1, () -> invoker.newInstance(-1, 10));
    }

    /**
     * EB-002：索引等于构造器总数（越界）时调用被拒绝。
     * <p>
     * 依据：公共约定 5。
     */
    @Test
    void eb002_indexEqualsConstructorCountRejected() {
        int count = TestConstructorEntity.class.getDeclaredConstructors().length;
        assertTrue(count > 0, "夹具 A 应至少声明 1 个构造器");
        assertInvalidIndexRejected(count, () -> invoker.newInstance(count, 10));
    }

    /**
     * EB-003：索引为最小整型（Integer.MIN_VALUE）时调用被拒绝。
     * <p>
     * 依据：公共约定 5（极端索引值）。
     */
    @Test
    void eb003_minIntIndexRejected() {
        assertInvalidIndexRejected(Integer.MIN_VALUE, () -> invoker.newInstance(Integer.MIN_VALUE, 10));
    }

    /**
     * EB-004：索引为最大整型（Integer.MAX_VALUE）时调用被拒绝。
     * <p>
     * 依据：公共约定 5（极端索引值）。
     */
    @Test
    void eb004_maxIntIndexRejected() {
        assertInvalidIndexRejected(Integer.MAX_VALUE, () -> invoker.newInstance(Integer.MAX_VALUE, 10));
    }

    /**
     * EB-005：非法索引的异常类型不是 {@code IndexOutOfBoundsException}。
     * <p>
     * 依据：公共约定 5（统一异常类型，不使用 IndexOutOfBoundsException）；
     * 两条路径顶层异常均非 IndexOutOfBoundsException（附录 B 登记的 MethodHandle
     * 差异体现在异常类型与消息上，由 EB-001 ~ EB-004 / EB-006 承载，本条仅断言排除项）。
     */
    @Test
    void eb005_rejectionIsNotIndexOutOfBoundsException() {
        RuntimeException e = assertThrows(RuntimeException.class, () -> invoker.newInstance(-1, 10),
                "非法索引调用应被拒绝");
        assertFalse(e instanceof IndexOutOfBoundsException,
                "异常类型不得是 IndexOutOfBoundsException，实际 " + e.getClass().getName());
    }

    /**
     * EB-006：非法索引的异常消息可读且包含索引值。
     * <p>
     * 依据：公共约定 5（消息形如 {@code Invalid constructor index: <index>}）；
     * 字节码路径按约定消息断言，MethodHandle 路径按附录 B 实测口径断言消息含索引值。
     */
    @Test
    void eb006_rejectionMessageContainsIndex() {
        assertInvalidIndexRejected(-1, () -> invoker.newInstance(-1, 10));
    }

    // ==================== 4.2 参数数量与类型不匹配（EB-007 ~ EB-014） ====================

    /**
     * EB-007：向 {@code int} 参数传 {@code String}，类型不匹配被拒绝（通常为 ClassCastException）。
     * <p>
     * 依据：公共约定 4.2 组契约（ConstructorInvoker 不做参数类型前置校验，由 JVM 强制转换失败暴露）。
     */
    @Test
    void eb007_stringValueForIntParameterRejected() {
        int index = testEntityIndexOf(int.class);
        assertRejectedWithCause(ClassCastException.class, () -> invoker.newInstance(index, "abc"));
    }

    /**
     * EB-008：向 {@code int} 参数传 {@code long}，不做类型拓宽、被拒绝。
     * <p>
     * 依据：公共约定 4.2 组契约（不自动拓宽；Integer 与 Long 互不兼容，强制转换失败）。
     */
    @Test
    void eb008_longValueForIntParameterRejectedWithoutWidening() {
        int index = testEntityIndexOf(int.class);
        assertRejectedWithCause(ClassCastException.class, () -> invoker.newInstance(index, 100L));
    }

    /**
     * EB-009：参数数量不足（{@code (int, long)} 构造器只传 1 个）被拒绝。
     * <p>
     * 依据：公共约定 4.2 组契约（数量不符由底层暴露，字节码路径越界读数组、
     * MethodHandle 路径 spreader 长度校验，均为运行时异常）。
     */
    @Test
    void eb009_insufficientArgumentsRejected() {
        int index = testEntityIndexOf(int.class, long.class);
        assertThrows(RuntimeException.class, () -> invoker.newInstance(index, 10));
    }

    /**
     * EB-010：参数数量过多（{@code (int)} 构造器传 2 个）应被拒绝。
     * <p>
     * 依据：公共约定 4.2 组契约（参数数量不符抛异常，不产生误成功）。
     * <p>
     * <b>已知实现差异：</b>MethodHandle 路径按 spreader 长度校验拒绝
     * （RuntimeException，根因 IllegalArgumentException）；字节码路径实测对多余参数
     * 静默忽略并实例化成功，与本条契约不符。本用例按文档契约断言
     * （依据测试规范「文档与代码冲突时以文档为准」），字节码路径实际运行失败
     * 以暴露该实现缺陷，差异已在用例文档附录 B 登记待对齐。
     */
    @Test
    void eb010_excessArgumentsRejected() {
        int index = testEntityIndexOf(int.class);
        assertThrows(RuntimeException.class, () -> invoker.newInstance(index, 10, 20),
                "参数数量过多应被拒绝，不得静默忽略多余参数");
    }

    /**
     * EB-011：向 {@code String} 参数传不兼容类型（Integer 123）被拒绝，根因 ClassCastException。
     * <p>
     * 依据：公共约定 4.2 组契约（引用类型不兼容抛 ClassCastException）。
     */
    @Test
    void eb011_incompatibleValueForStringParameterRejected() {
        int index = testEntityIndexOf(String.class);
        assertRejectedWithCause(ClassCastException.class, () -> invoker.newInstance(index, 123));
    }

    /**
     * EB-012：向 {@code Integer} 参数传 {@code String} 被拒绝，根因 ClassCastException。
     * <p>
     * 依据：公共约定 4.2 组契约。
     */
    @Test
    void eb012_stringValueForIntegerParameterRejected() {
        int index = testEntityIndexOf(Integer.class);
        assertRejectedWithCause(ClassCastException.class, () -> invoker.newInstance(index, "abc"));
    }

    /**
     * EB-013：包装类型与基本类型参数不互匹配（{@code Integer.class} 查不到 {@code (int)} 构造器）。
     * <p>
     * 依据：公共约定 4（精确匹配，int 与 Integer 视为不同类型、各占独立索引）。
     * <p>
     * <b>文档矛盾点取舍：</b>文档预期「返回 -1」与夹具 A 同时声明 {@code (Integer)}
     * 构造器的事实冲突（Arrays.equals 精确匹配下 {@code Integer.class} 会命中该构造器，
     * 实测返回有效索引 7 而非 -1）。本用例按公共约定 4 的意图落地：断言 int 与 Integer
     * 的索引互不相同（不误匹配），并以不含 {@code (Integer)} 构造器的夹具 B 验证
     * {@code Integer.class} 查询返回 -1；该矛盾点已在用例文档附录 B 登记待修订。
     */
    @Test
    void eb013_primitiveAndWrapperParameterTypesNotInterchangeable() {
        int intIndex = testEntityIndexOf(int.class);
        int integerIndex = testEntityIndexOf(Integer.class);
        assertTrue(intIndex >= 0, "int 构造器应有独立索引");
        assertTrue(integerIndex >= 0, "Integer 构造器应有独立索引");
        assertNotEquals(intIndex, integerIndex, "int 与 Integer 视为不同类型，各占独立索引");

        // 夹具 B 无 (Integer) 构造器：Integer.class 查询不得误匹配任何基本类型构造器
        ConstructorAccessors visibilityAccessors = ConstructorAccessors.of(ConstructorVisibilityEntity.class);
        assertEquals(-1, visibilityAccessors.getConstructorIndex(Integer.class),
                "无 (Integer) 构造器的目标类上 Integer.class 查询应返回 -1");
    }

    /**
     * EB-014：参数数组为 {@code null} 时，无参构造器调用成功（不读取 args），
     * 有参构造器读取 null 数组元素时被拒绝（根因 NullPointerException）。
     * <p>
     * 依据：公共约定 4.2 组契约。
     * <p>
     * <b>已知实现差异：</b>MethodHandle 路径对无参构造器的 {@code newInstance(0, (Object[]) null)}
     * 实测抛 {@code RuntimeException}（WrongMethodTypeException：无参 handle 不接受 args 参数），
     * 与本条「无参构造器调用成功」契约不符。本用例按文档契约断言
     * （依据测试规范「文档与代码冲突时以文档为准」），MethodHandle 路径实际运行失败
     * 以暴露该实现缺陷，差异已在用例文档附录 B 登记待对齐。
     */
    @Test
    void eb014_nullArgsArrayHandledByArity() {
        // 无参构造器：不读取 args，调用成功
        Object noArgInstance = assertDoesNotThrow(() -> invoker.newInstance(NO_ARG_INDEX, (Object[]) null),
                "无参构造器不应读取 args 数组");
        assertTrue(noArgInstance instanceof TestConstructorEntity);

        // 有参构造器：读取 null 数组元素，根因 NullPointerException
        int twoArgIndex = testEntityIndexOf(int.class, long.class);
        assertRejectedWithCause(NullPointerException.class,
                () -> invoker.newInstance(twoArgIndex, (Object[]) null));
    }

    // ==================== 4.3 null 值与 synthetic 边界（EB-015 ~ EB-018） ====================

    /**
     * EB-015：基本类型参数传 {@code null}，拆箱失败被拒绝（根因 NullPointerException）。
     * <p>
     * 依据：公共约定 4.2 组契约（基本类型拆箱遇 null 抛 NullPointerException）。
     */
    @Test
    void eb015_nullForPrimitiveParameterRejected() {
        int index = testEntityIndexOf(int.class);
        assertRejectedWithCause(NullPointerException.class,
                () -> invoker.newInstance(index, new Object[]{null}));
    }

    /**
     * EB-016：引用类型 {@code String} 参数传 {@code null} 实例化成功，目标字段为 null。
     * <p>
     * 依据：公共约定 4.2 组契约（引用类型参数允许 null）。
     */
    @Test
    void eb016_nullAcceptedForStringParameter() {
        int index = testEntityIndexOf(String.class);
        TestConstructorEntity entity = newTestEntity(index, (String) null);
        assertNull(entity.getStringValue(), "String 参数允许 null，字段应为 null");
    }

    /**
     * EB-017：引用类型 {@code Integer} 参数传 {@code null} 实例化成功，目标字段为 null。
     * <p>
     * 依据：公共约定 4.2 组契约（引用类型参数允许 null）。
     */
    @Test
    void eb017_nullAcceptedForIntegerParameter() {
        int index = testEntityIndexOf(Integer.class);
        TestConstructorEntity entity = newTestEntity(index, (Integer) null);
        assertNull(entity.getIntegerValue(), "Integer 参数允许 null，字段应为 null");
    }

    /**
     * EB-018：非静态内部类构造器省略外部实例（参数数量不符）被拒绝，且状态不被污染
     * （随后以正确参数调用仍成功）。
     * <p>
     * 依据：README「当前类 · synthetic」行（synthetic 构造器需显式传入外部实例）；
     * 字节码路径根因为 ClassCastException（首参强转外部类型失败），
     * MethodHandle 路径根因为 IllegalArgumentException（spreader 长度校验），
     * 两条路径均以运行时异常拦截、满足「抛异常」契约。
     */
    @Test
    void eb018_innerClassConstructorWithoutOuterInstanceRejected() {
        Class<?> innerClass = ConstructorOuterEntity.ConstructorInnerEntity.class;
        int index = ConstructorAccessors.of(innerClass)
                .getConstructorIndex(ConstructorOuterEntity.class, int.class);
        assertTrue(index >= 0, "内部类 synthetic 构造器应可索引");

        ConstructorInvoker innerInvoker = invokerFor(innerClass);
        // 仅传内部类自身参数、省略外部实例：参数数量不符被拦截
        assertThrows(RuntimeException.class, () -> innerInvoker.newInstance(index, 7),
                "省略外部实例应按参数数量不符被拦截");

        // 拦截不得产生脏状态：以正确参数（外部实例 + int）再次调用应成功
        ConstructorOuterEntity outer = new ConstructorOuterEntity(1);
        Object instance = assertDoesNotThrow(() -> innerInvoker.newInstance(index, outer, 7),
                "拦截后以正确参数调用应仍成功");
        assertEquals(7, ((ConstructorOuterEntity.ConstructorInnerEntity) instance).getInnerValue());
    }

    // ==================== 4.4 数值与字符极值（EB-019 ~ EB-028） ====================

    /**
     * EB-019：{@code int} 参数极值（MIN_VALUE / MAX_VALUE / 0 / -1 / 1）传递不丢失精度。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致）。
     */
    @Test
    void eb019_intExtremeValuesPassedExactly() {
        int index = testEntityIndexOf(int.class);
        int[] values = {Integer.MIN_VALUE, Integer.MAX_VALUE, 0, -1, 1};
        for (int value : values) {
            assertEquals(value, newTestEntity(index, value).getIntValue(),
                    "int 极值 " + value + " 应精确传递");
        }
    }

    /**
     * EB-020：{@code long} 参数极值（MIN_VALUE / MAX_VALUE）传递不丢失精度。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致）。
     */
    @Test
    void eb020_longExtremeValuesPassedExactly() {
        int index = testEntityIndexOf(long.class);
        assertEquals(Long.MIN_VALUE, newTestEntity(index, Long.MIN_VALUE).getLongValue());
        assertEquals(Long.MAX_VALUE, newTestEntity(index, Long.MAX_VALUE).getLongValue());
    }

    /**
     * EB-021：{@code float} 全量特殊值按 {@code Float.compare} 语义精确传递
     * （含 -0.0f 与 0.0f 可区分、NaN 判等）。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致）。
     */
    @Test
    void eb021_floatSpecialValuesPassedExactly() {
        int index = testEntityIndexOf(float.class);
        float[] values = {Float.MIN_VALUE, Float.MAX_VALUE, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NaN, 0.0f, -0.0f};
        for (float value : values) {
            float actual = newTestEntity(index, value).getFloatValue();
            assertEquals(0, Float.compare(value, actual),
                    "float 特殊值 " + value + " 应按 Float.compare 语义一致传递");
        }
        // 0.0f 与 -0.0f 可区分：分别传递后互相可区分
        assertEquals(0, Float.compare(0.0f, newTestEntity(index, 0.0f).getFloatValue()));
        assertTrue(Float.compare(0.0f, newTestEntity(index, -0.0f).getFloatValue()) > 0,
                "-0.0f 与 0.0f 应可区分（Float.compare(-0.0f, 0.0f) < 0）");
    }

    /**
     * EB-022：{@code double} 全量特殊值按 {@code Double.compare} 语义精确传递
     * （含 -0.0 与 0.0 可区分、NaN 判等）。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致）。
     */
    @Test
    void eb022_doubleSpecialValuesPassedExactly() {
        int index = testEntityIndexOf(double.class);
        double[] values = {Double.MIN_VALUE, Double.MAX_VALUE, Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY, Double.NaN, 0.0, -0.0};
        for (double value : values) {
            double actual = newTestEntity(index, value).getDoubleValue();
            assertEquals(0, Double.compare(value, actual),
                    "double 特殊值 " + value + " 应按 Double.compare 语义一致传递");
        }
        assertTrue(Double.compare(0.0, newTestEntity(index, -0.0).getDoubleValue()) > 0,
                "-0.0 与 0.0 应可区分（Double.compare(-0.0, 0.0) < 0）");
    }

    /**
     * EB-023：{@code boolean} 两态（true / false）精确传递。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致）。
     */
    @Test
    void eb023_booleanBothStatesPassedExactly() {
        int index = testEntityIndexOf(boolean.class);
        assertTrue(newTestEntity(index, true).isBooleanValue());
        assertFalse(newTestEntity(index, false).isBooleanValue());
    }

    /**
     * EB-024：{@code byte} 边界（MIN_VALUE / MAX_VALUE / 0 / -1）精确传递。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致）。
     */
    @Test
    void eb024_byteBoundariesPassedExactly() {
        int index = testEntityIndexOf(byte.class);
        byte[] values = {Byte.MIN_VALUE, Byte.MAX_VALUE, (byte) 0, (byte) -1};
        for (byte value : values) {
            assertEquals(value, newTestEntity(index, value).getByteValue(),
                    "byte 边界值 " + value + " 应精确传递");
        }
    }

    /**
     * EB-025：{@code short} 边界（MIN_VALUE / MAX_VALUE）精确传递。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致）。
     */
    @Test
    void eb025_shortBoundariesPassedExactly() {
        int index = testEntityIndexOf(short.class);
        assertEquals(Short.MIN_VALUE, newTestEntity(index, Short.MIN_VALUE).getShortValue());
        assertEquals(Short.MAX_VALUE, newTestEntity(index, Short.MAX_VALUE).getShortValue());
    }

    /**
     * EB-026：{@code char} 边界与 Unicode（MIN_VALUE / MAX_VALUE / '\u0000' / '中' / '\uFFFF'）精确传递。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致）。
     */
    @Test
    void eb026_charBoundariesAndUnicodePassedExactly() {
        int index = testEntityIndexOf(char.class);
        char[] values = {Character.MIN_VALUE, Character.MAX_VALUE, '\u0000', '中', '\uFFFF'};
        for (char value : values) {
            assertEquals(value, newTestEntity(index, value).getCharValue(),
                    "char 值 " + (int) value + " 应精确传递");
        }
    }

    /**
     * EB-027：{@code String} 特殊值（空串、空白、换行、制表、反斜杠、双引号、字面 "null"、中文）
     * 完全一致传递，与 null 值可区分。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致、无转义）。
     */
    @Test
    void eb027_stringSpecialValuesPassedExactly() {
        int index = testEntityIndexOf(String.class);
        String[] values = {"", " ", "\n", "\t", "\\", "\"", "null", "中文"};
        for (String value : values) {
            assertEquals(value, newTestEntity(index, value).getStringValue(),
                    "String 特殊值应无转义地完全一致传递");
        }
    }

    /**
     * EB-028：8 参（全基本类型）构造器一次性传入各类型极值组合，全部字段精确一致。
     * <p>
     * 依据：公共约定（极端取值下参数传递精确一致）。
     */
    @Test
    void eb028_eightArgExtremeValueCombinationPassedExactly() {
        int index = testEntityIndexOf(byte.class, short.class, int.class, long.class,
                float.class, double.class, boolean.class, char.class);
        TestConstructorEntity entity = newTestEntity(index,
                Byte.MIN_VALUE, Short.MAX_VALUE, Integer.MIN_VALUE, Long.MAX_VALUE,
                Float.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, false, '\uFFFF');
        assertEquals(Byte.MIN_VALUE, entity.getByteValue());
        assertEquals(Short.MAX_VALUE, entity.getShortValue());
        assertEquals(Integer.MIN_VALUE, entity.getIntValue());
        assertEquals(Long.MAX_VALUE, entity.getLongValue());
        assertEquals(0, Float.compare(Float.NEGATIVE_INFINITY, entity.getFloatValue()));
        assertEquals(0, Double.compare(Double.POSITIVE_INFINITY, entity.getDoubleValue()));
        assertFalse(entity.isBooleanValue());
        assertEquals('\uFFFF', entity.getCharValue());
    }
}
