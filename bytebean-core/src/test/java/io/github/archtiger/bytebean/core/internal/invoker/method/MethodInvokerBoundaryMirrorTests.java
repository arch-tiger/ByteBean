package io.github.archtiger.bytebean.core.internal.invoker.method;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.fixtures.method.BusinessCheckedException;
import io.github.archtiger.bytebean.core.fixtures.method.ExplodingMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ExplodingVariantsEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ManyParameterMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.PrimitiveZeroArgChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.PrimitiveZeroArgParentEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SingleArityMethodsEntity;
import io.github.archtiger.bytebean.core.Holder;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 两条基础 RawMethodInvoker 实现路径共用的边界用例集合（EB-001 ~ EB-047、EB-052 ~ EB-062）。
 * <p>
 * 用例与预期以 {@code docs/core/测试用例/MethodInvoker测试用例.md} 为准。
 */
abstract class MethodInvokerBoundaryMirrorTests {

    /** 返回指定声明类对应的基础 invoker。 */
    protected abstract RawMethodInvoker invoker(Class<?> declaringClass);

    /** 获取目标类的非空聚合访问器。 */
    private static MethodAccessors accessors(Class<?> targetClass) {
        Holder<MethodAccessors> holder = MethodAccessors.of(targetClass);
        assertTrue(holder.nonEmpty(), "目标类应可定位方法: " + targetClass.getName());
        return Objects.requireNonNull(holder.value());
    }

    /** 查询目标类的统一索引。 */
    private static int unifiedIndex(Class<?> targetClass, String name, Class<?>... parameterTypes) {
        return accessors(targetClass).indexOfNameAndParams(name, parameterTypes);
    }

    /** 查询声明类局部索引。 */
    protected static int localIndex(Class<?> declaringClass, String name, Class<?>... parameterTypes) {
        return MethodGroup.of(declaringClass).filterDeclared(declaringClass).methodAllList().stream()
                .filter(identify -> identify.access().method().getName().equals(name))
                .filter(identify -> Arrays.equals(identify.access().method().getParameterTypes(), parameterTypes))
                .findFirst()
                .map(MethodIdentify::index)
                .orElseThrow();
    }

    /** 查询声明类局部方法总数。 */
    protected static int localCount(Class<?> declaringClass) {
        return MethodGroup.of(declaringClass).filterDeclared(declaringClass).methodAllList().size();
    }

    /** 断言非法索引统一抛 IllegalArgumentException。 */
    protected static void assertIllegalIndex(Runnable action) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, action::run);
        assertFalse(IndexOutOfBoundsException.class.isInstance(error));
    }

    private RawMethodInvoker a() {
        return invoker(MethodEntity.class);
    }

    private int idx(String name, Class<?>... parameterTypes) {
        return localIndex(MethodEntity.class, name, parameterTypes);
    }

    /** EB-001：索引 -1 在所有 invoker 入口均被拒绝。 */
    @Test
    void eb001NegativeIndex() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        assertIllegalIndex(() -> invoker.invoke(-1, entity));
        assertIllegalIndex(() -> invoker.invoke(-1, entity, new Object[]{}));
        assertIllegalIndex(() -> invoker.intInvoke(-1, entity));
        assertIllegalIndex(() -> invoker.longInvoke(-1, entity));
        assertIllegalIndex(() -> invoker.floatInvoke(-1, entity));
        assertIllegalIndex(() -> invoker.doubleInvoke(-1, entity));
        assertIllegalIndex(() -> invoker.booleanInvoke(-1, entity));
        assertIllegalIndex(() -> invoker.byteInvoke(-1, entity));
        assertIllegalIndex(() -> invoker.shortInvoke(-1, entity));
        assertIllegalIndex(() -> invoker.charInvoke(-1, entity));
        assertIllegalIndex(() -> invoker.invoke1(-1, entity, 1));
        assertIllegalIndex(() -> invoker.invokeInt1(-1, entity, 1));
        assertIllegalIndex(() -> invoker.invokeLong1(-1, entity, 1L));
        assertIllegalIndex(() -> invoker.invokeFloat1(-1, entity, 1.0f));
        assertIllegalIndex(() -> invoker.invokeDouble1(-1, entity, 1.0));
        assertIllegalIndex(() -> invoker.invokeBoolean1(-1, entity, true));
        assertIllegalIndex(() -> invoker.invokeByte1(-1, entity, (byte) 1));
        assertIllegalIndex(() -> invoker.invokeShort1(-1, entity, (short) 1));
        assertIllegalIndex(() -> invoker.invokeChar1(-1, entity, 'A'));
        assertIllegalIndex(() -> invoker.invoke2(-1, entity, 1, 2));
        assertIllegalIndex(() -> invoker.invoke3(-1, entity, 1, 2, 3));
        assertIllegalIndex(() -> invoker.invoke4(-1, entity, 1, 2, 3, 4));
        assertIllegalIndex(() -> invoker.invoke5(-1, entity, 1, 2, 3, 4, 5));
    }

    /** EB-002：索引等于方法总数时越界。 */
    @Test
    void eb002IndexEqualsMethodCount() {
        int outOfRange = localCount(MethodEntity.class);
        assertIllegalIndex(() -> a().invoke(outOfRange, new MethodEntity()));
    }

    /** EB-003：索引为 Integer.MIN_VALUE 时越界。 */
    @Test
    void eb003MinIntegerIndex() {
        assertIllegalIndex(() -> a().invoke(Integer.MIN_VALUE, new MethodEntity()));
    }

    /** EB-004：索引为 Integer.MAX_VALUE 时越界。 */
    @Test
    void eb004MaxIntegerIndex() {
        assertIllegalIndex(() -> a().invoke(Integer.MAX_VALUE, new MethodEntity()));
    }

    /** EB-005：越界异常类型不是 IndexOutOfBoundsException。 */
    @Test
    void eb005ExceptionType() {
        RuntimeException error = assertThrows(IllegalArgumentException.class,
                () -> a().invoke(localCount(MethodEntity.class), new MethodEntity()));
        assertFalse(error instanceof IndexOutOfBoundsException);
    }

    /** EB-006：异常消息包含索引值。 */
    @Test
    void eb006ExceptionMessage() {
        int outOfRange = localCount(MethodEntity.class);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> a().invoke(outOfRange, new MethodEntity()));
        assertTrue(error.getMessage().contains(Integer.toString(outOfRange)));
    }

    /** EB-007：intInvoke 调用 String 返回值方法抛 IllegalArgumentException。 */
    @Test
    void eb007IntInvokeStringReturn() {
        assertThrows(IllegalArgumentException.class, () -> a().intInvoke(idx("getString"), new MethodEntity()));
    }

    /** EB-008：longInvoke 调用 int 返回值方法抛 IllegalArgumentException。 */
    @Test
    void eb008LongInvokeIntReturn() {
        assertThrows(IllegalArgumentException.class, () -> a().longInvoke(idx("getInt"), new MethodEntity()));
    }

    /** EB-009：floatInvoke 调用 int 返回值方法抛 IllegalArgumentException。 */
    @Test
    void eb009FloatInvokeIntReturn() {
        assertThrows(IllegalArgumentException.class, () -> a().floatInvoke(idx("getInt"), new MethodEntity()));
    }

    /** EB-010：doubleInvoke 调用 String 返回值方法抛 IllegalArgumentException。 */
    @Test
    void eb010DoubleInvokeStringReturn() {
        assertThrows(IllegalArgumentException.class, () -> a().doubleInvoke(idx("getString"), new MethodEntity()));
    }

    /** EB-011：booleanInvoke 调用 int 返回值方法抛 IllegalArgumentException。 */
    @Test
    void eb011BooleanInvokeIntReturn() {
        assertThrows(IllegalArgumentException.class, () -> a().booleanInvoke(idx("getInt"), new MethodEntity()));
    }

    /** EB-012：byteInvoke 调用 int 返回值方法抛 IllegalArgumentException。 */
    @Test
    void eb012ByteInvokeIntReturn() {
        assertThrows(IllegalArgumentException.class, () -> a().byteInvoke(idx("getInt"), new MethodEntity()));
    }

    /** EB-013：shortInvoke 调用 int 返回值方法抛 IllegalArgumentException。 */
    @Test
    void eb013ShortInvokeIntReturn() {
        assertThrows(IllegalArgumentException.class, () -> a().shortInvoke(idx("getInt"), new MethodEntity()));
    }

    /** EB-014：charInvoke 调用 int 返回值方法抛 IllegalArgumentException。 */
    @Test
    void eb014CharInvokeIntReturn() {
        assertThrows(IllegalArgumentException.class, () -> a().charInvoke(idx("getInt"), new MethodEntity()));
    }

    /** EB-015：向 int 参数传 String 抛 ClassCastException。 */
    @Test
    void eb015StringToInt() {
        assertThrows(ClassCastException.class, () -> a().invoke(idx("setInt", int.class), new MethodEntity(), "abc"));
    }

    /** EB-016：向 int 参数传 long 抛 ClassCastException。 */
    @Test
    void eb016LongToInt() {
        assertThrows(ClassCastException.class, () -> a().invoke(idx("setInt", int.class), new MethodEntity(), 100L));
    }

    /** EB-017：向 int 参数传 null 抛 NPE。 */
    @Test
    void eb017NullToInt() {
        assertThrows(NullPointerException.class, () -> a().invoke(idx("setInt", int.class), new MethodEntity(), new Object[]{null}));
    }

    /** EB-018：向 long 参数传 null 抛 NPE。 */
    @Test
    void eb018NullToLong() {
        assertThrows(NullPointerException.class, () -> a().invoke(idx("setLong", long.class), new MethodEntity(), new Object[]{null}));
    }

    /** EB-019：向 boolean 参数传 null 抛 NPE。 */
    @Test
    void eb019NullToBoolean() {
        assertThrows(NullPointerException.class, () -> a().invoke(idx("setBoolean", boolean.class), new MethodEntity(), new Object[]{null}));
    }

    /** EB-020：单参特化 API 向基本类型传 null 抛 NPE。 */
    @Test
    void eb020NullToPrimitiveSpecialized() {
        assertThrows(NullPointerException.class, () -> a().invoke1(idx("setInt", int.class), new MethodEntity(), (Object) null));
    }

    /** EB-021：引用类型参数允许 null。 */
    @Test
    void eb021NullToReference() {
        MethodEntity entity = new MethodEntity();
        a().invoke1(idx("setString", String.class), entity, null);
        assertNull(a().invoke(idx("getString"), entity));
    }

    /** EB-022：向引用类型参数传不兼容类型抛 ClassCastException。 */
    @Test
    void eb022IncompatibleReference() {
        assertThrows(ClassCastException.class, () -> a().invoke1(idx("setString", String.class), new MethodEntity(), 123));
    }

    /** EB-023：null 实例调用无参方法抛 NPE。 */
    @Test
    void eb023NullInstanceInvoke() {
        assertThrows(NullPointerException.class, () -> a().invoke(idx("getInt"), null));
    }

    /** EB-024：null 实例调用特化 invoke1 抛 NPE。 */
    @Test
    void eb024NullInstanceInvoke1() {
        assertThrows(NullPointerException.class, () -> a().invoke1(idx("setInt", int.class), null, 42));
    }

    /** EB-025：null 实例调用基本类型返回值 API 抛 NPE。 */
    @Test
    void eb025NullInstancePrimitiveReturn() {
        assertThrows(NullPointerException.class, () -> a().intInvoke(idx("getInt"), null));
    }

    /** EB-026：null 实例调用基本类型参数 API 抛 NPE。 */
    @Test
    void eb026NullInstancePrimitiveArg() {
        assertThrows(NullPointerException.class, () -> a().invokeInt1(idx("setInt", int.class), null, 42));
    }

    /** EB-027：int 参数极值。 */
    @Test
    void eb027IntParameterExtremes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (int value : new int[]{Integer.MIN_VALUE, Integer.MAX_VALUE, 0, -1, 1}) {
            invoker.invokeInt1(idx("setInt", int.class), entity, value);
            assertEquals(value, invoker.intInvoke(idx("getInt"), entity));
        }
    }

    /** EB-028：long 参数极值。 */
    @Test
    void eb028LongParameterExtremes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (long value : new long[]{Long.MIN_VALUE, Long.MAX_VALUE, 0L, -1L}) {
            invoker.invokeLong1(idx("setLong", long.class), entity, value);
            assertEquals(value, invoker.longInvoke(idx("getLong"), entity));
        }
    }

    /** EB-029：float 全量特殊值。 */
    @Test
    void eb029FloatParameterExtremes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (float value : new float[]{Float.MIN_VALUE, Float.MAX_VALUE, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NaN, 0.0f, -0.0f}) {
            invoker.invokeFloat1(idx("setFloat", float.class), entity, value);
            assertEquals(Float.compare(value, invoker.floatInvoke(idx("getFloat"), entity)), 0);
        }
    }

    /** EB-030：double 全量特殊值。 */
    @Test
    void eb030DoubleParameterExtremes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (double value : new double[]{Double.MIN_VALUE, Double.MAX_VALUE, Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY, Double.NaN, 0.0, -0.0}) {
            invoker.invokeDouble1(idx("setDouble", double.class), entity, value);
            assertEquals(Double.compare(value, invoker.doubleInvoke(idx("getDouble"), entity)), 0);
        }
    }

    /** EB-031：boolean 两态。 */
    @Test
    void eb031BooleanParameterExtremes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (boolean value : new boolean[]{true, false}) {
            invoker.invokeBoolean1(idx("setBoolean", boolean.class), entity, value);
            assertEquals(value, invoker.booleanInvoke(idx("getBoolean"), entity));
        }
    }

    /** EB-032：byte 边界。 */
    @Test
    void eb032ByteParameterExtremes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (byte value : new byte[]{Byte.MIN_VALUE, Byte.MAX_VALUE, (byte) 0, (byte) -1}) {
            invoker.invokeByte1(idx("setByte", byte.class), entity, value);
            assertEquals(value, invoker.byteInvoke(idx("getByte"), entity));
        }
    }

    /** EB-033：short 边界。 */
    @Test
    void eb033ShortParameterExtremes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (short value : new short[]{Short.MIN_VALUE, Short.MAX_VALUE}) {
            invoker.invokeShort1(idx("setShort", short.class), entity, value);
            assertEquals(value, invoker.shortInvoke(idx("getShort"), entity));
        }
    }

    /** EB-034：char 边界与 Unicode。 */
    @Test
    void eb034CharParameterExtremes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (char value : new char[]{Character.MIN_VALUE, Character.MAX_VALUE, '\u0000', '中', '\uFFFF'}) {
            invoker.invokeChar1(idx("setChar", char.class), entity, value);
            assertEquals(value, invoker.charInvoke(idx("getChar"), entity));
        }
    }

    /** EB-035：String 特殊值。 */
    @Test
    void eb035StringParameterExtremes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (String value : new String[]{"", " ", "\n", "\t", "\\", "\"", "中", "null"}) {
            invoker.invoke1(idx("setString", String.class), entity, value);
            assertEquals(value, invoker.invoke(idx("getString"), entity));
        }
    }

    /** EB-036：intInvoke 返回极值。 */
    @Test
    void eb036IntReturnExtremes() {
        assertEquals(Integer.MIN_VALUE, a().intInvoke(idx("getIntMinValue"), new MethodEntity()));
        assertEquals(Integer.MAX_VALUE, a().intInvoke(idx("getIntMaxValue"), new MethodEntity()));
        assertEquals(0, a().intInvoke(idx("getInt"), new MethodEntity()));
        MethodEntity negative = new MethodEntity();
        a().invokeInt1(idx("setInt", int.class), negative, -1);
        assertEquals(-1, a().intInvoke(idx("getInt"), negative));
    }

    /** EB-037：longInvoke 返回极值。 */
    @Test
    void eb037LongReturnExtremes() {
        assertEquals(Long.MIN_VALUE, a().longInvoke(idx("getLongMinValue"), new MethodEntity()));
        assertEquals(Long.MAX_VALUE, a().longInvoke(idx("getLongMaxValue"), new MethodEntity()));
    }

    /** EB-038：浮点特殊值返回。 */
    @Test
    void eb038FloatingReturnExtremes() {
        RawMethodInvoker invoker = a();
        MethodEntity entity = new MethodEntity();
        assertEquals(0, Float.compare(Float.NaN, invoker.floatInvoke(idx("getFloatNaN"), entity)));
        assertEquals(0, Float.compare(Float.POSITIVE_INFINITY, invoker.floatInvoke(idx("getFloatInfinity"), entity)));
        assertEquals(0, Double.compare(Double.NaN, invoker.doubleInvoke(idx("getDoubleNaN"), entity)));
        assertEquals(0, Double.compare(Double.POSITIVE_INFINITY, invoker.doubleInvoke(idx("getDoubleInfinity"), entity)));
    }

    /** EB-039：boolean 返回值两态。 */
    @Test
    void eb039BooleanReturnExtremes() {
        assertTrue(a().booleanInvoke(idx("getBooleanTrue"), new MethodEntity()));
        assertFalse(a().booleanInvoke(idx("getBooleanFalse"), new MethodEntity()));
    }

    /** EB-040：byte / short / char 极值返回。 */
    @Test
    void eb040OtherPrimitiveReturnExtremes() {
        RawMethodInvoker invoker = a();
        MethodEntity entity = new MethodEntity();
        assertEquals(Byte.MAX_VALUE, invoker.byteInvoke(idx("getByteMaxValue"), entity));
        assertEquals(Short.MAX_VALUE, invoker.shortInvoke(idx("getShortMaxValue"), entity));
        assertEquals(Character.MAX_VALUE, invoker.charInvoke(idx("getCharMaxValue"), entity));
    }

    /** EB-041：高强度连续调用同一方法。 */
    @Test
    void eb041HighFrequencySameMethod() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (int i = 0; i < 1000; i++) {
            invoker.invokeInt1(idx("setInt", int.class), entity, i);
            assertEquals(i, invoker.intInvoke(idx("getInt"), entity));
        }
    }

    /** EB-042：超高强度连续调用。 */
    @Test
    void eb042VeryHighFrequencySameMethod() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (int i = 0; i < 10000; i++) {
            invoker.invokeInt1(idx("setInt", int.class), entity, i);
            assertEquals(i, invoker.intInvoke(idx("getInt"), entity));
        }
    }

    /** EB-043：多方法交替调用互不干扰。 */
    @Test
    void eb043AlternatingMethods() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        for (int i = 0; i < 100; i++) {
            invoker.invokeInt1(idx("setInt", int.class), entity, i);
            invoker.invokeLong1(idx("setLong", long.class), entity, i);
            invoker.invokeFloat1(idx("setFloat", float.class), entity, i);
            invoker.invokeDouble1(idx("setDouble", double.class), entity, i);
            invoker.invokeBoolean1(idx("setBoolean", boolean.class), entity, i % 2 == 0);
            invoker.invokeByte1(idx("setByte", byte.class), entity, (byte) i);
            invoker.invokeShort1(idx("setShort", short.class), entity, (short) i);
            invoker.invokeChar1(idx("setChar", char.class), entity, (char) i);
        }
        assertEquals(99, invoker.intInvoke(idx("getInt"), entity));
        assertEquals(99L, invoker.longInvoke(idx("getLong"), entity));
        assertEquals(99.0f, invoker.floatInvoke(idx("getFloat"), entity));
        assertEquals(99.0, invoker.doubleInvoke(idx("getDouble"), entity));
        assertFalse(invoker.booleanInvoke(idx("getBoolean"), entity));
        assertEquals((byte) 99, invoker.byteInvoke(idx("getByte"), entity));
        assertEquals((short) 99, invoker.shortInvoke(idx("getShort"), entity));
        assertEquals((char) 99, invoker.charInvoke(idx("getChar"), entity));
    }

    /** EB-044：多实例状态相互独立。 */
    @Test
    void eb044MultipleInstances() {
        MethodEntity first = new MethodEntity();
        MethodEntity second = new MethodEntity();
        RawMethodInvoker invoker = a();
        invoker.invokeInt1(idx("setInt", int.class), first, 42);
        invoker.invokeInt1(idx("setInt", int.class), second, 99);
        assertEquals(42, invoker.intInvoke(idx("getInt"), first));
        assertEquals(99, invoker.intInvoke(idx("getInt"), second));
    }

    /** EB-045：递归方法调用。 */
    @Test
    void eb045RecursiveMethod() {
        assertEquals(3628800, a().intInvoke(idx("factorial", int.class), new MethodEntity(), 10));
    }

    /** EB-046：数组参数与数组返回值。 */
    @Test
    void eb046ArrayArguments() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = a();
        assertEquals(6, invoker.intInvoke(idx("sumArray", int[].class), entity, (Object) new int[]{1, 2, 3}));
        invoker.invokeInt1(idx("setInt", int.class), entity, 10);
        assertArrayEquals(new int[]{10, 11, 12}, (int[]) invoker.invoke(idx("getIntArray"), entity));
    }

    /** EB-047：8 参数方法全部基本类型传递。 */
    @Test
    void eb047EightPrimitiveArguments() {
        MethodEntity entity = new MethodEntity();
        Class<?>[] types = {byte.class, short.class, int.class, long.class, float.class, double.class, boolean.class, char.class};
        a().invoke(idx("setAllPrimitives", types), entity, (byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A');
        RawMethodInvoker invoker = a();
        assertEquals((byte) 1, invoker.byteInvoke(idx("getByte"), entity));
        assertEquals((short) 2, invoker.shortInvoke(idx("getShort"), entity));
        assertEquals(3, invoker.intInvoke(idx("getInt"), entity));
        assertEquals(4L, invoker.longInvoke(idx("getLong"), entity));
        assertEquals(5.0f, invoker.floatInvoke(idx("getFloat"), entity));
        assertEquals(6.0, invoker.doubleInvoke(idx("getDouble"), entity));
        assertTrue(invoker.booleanInvoke(idx("getBoolean"), entity));
        assertEquals('A', invoker.charInvoke(idx("getChar"), entity));
    }

    /** EB-052：参数数量跨过 10 个特化分支边界后仍可由通用入口调用。 */
    @Test
    void eb052MoreThanTenArguments() {
        Class<?>[] parameterTypes = new Class<?>[11];
        Arrays.fill(parameterTypes, int.class);
        Object[] arguments = new Object[11];
        for (int i = 0; i < arguments.length; i++) {
            arguments[i] = i + 1;
        }

        int index = localIndex(ManyParameterMethodEntity.class, "sumEleven", parameterTypes);
        Object result = invoker(ManyParameterMethodEntity.class)
                .invoke(index, new ManyParameterMethodEntity(), arguments);
        assertEquals(66, result);
    }

    /** EB-053：0 参桶索引不得被 1 参特化入口错派，必须按非法索引拒绝。 */
    @Test
    void eb053ZeroArgIndexRejectedByOneArgEntries() {
        int zeroArgIndex = idx("getInt");
        assertIllegalIndex(() -> a().invoke1(zeroArgIndex, new MethodEntity(), 1));
        assertIllegalIndex(() -> a().invokeInt1(zeroArgIndex, new MethodEntity(), 1));
    }

    /** EB-054：同返回类型方法跨多个桶与参数类型子段时，特化入口按原局部索引逐段命中。 */
    @Test
    void eb054PrimitiveReturnAcrossSegments() {
        RawMethodInvoker invoker = a();
        MethodEntity entity = new MethodEntity();

        // 0 参桶、int 参数子段、int[] 引用参数子段、2 参桶、3 参桶的 int 返回方法
        int zeroArg = idx("getInt");
        int oneArgPrimitive = idx("addInt", int.class);
        int oneArgReference = idx("sumArray", int[].class);
        int twoArg = idx("addTwoInts", int.class, int.class);
        int threeArg = idx("addThreeInts", int.class, int.class, int.class);

        // 这些索引分散在多个不连续段中，段间夹着其他返回类型的方法
        assertTrue(zeroArg < oneArgPrimitive && oneArgPrimitive < oneArgReference
                && oneArgReference < twoArg && twoArg < threeArg);

        assertEquals(0, invoker.intInvoke(zeroArg, entity));
        assertEquals(5, invoker.intInvoke(oneArgPrimitive, entity, 5));
        assertEquals(6, invoker.intInvoke(oneArgReference, entity, (Object) new int[]{1, 2, 3}));
        assertEquals(7, invoker.intInvoke(twoArg, entity, 3, 4));
        assertEquals(9, invoker.intInvoke(threeArg, entity, 2, 3, 4));
    }

    /** EB-055：单成员参数桶与单方法通用入口拒绝其他局部索引，不得忽略编号直接分派。 */
    @Test
    void eb055SingleMemberDispatchRejectsOtherIndices() {
        SingleArityMethodsEntity entity = new SingleArityMethodsEntity();
        RawMethodInvoker invoker = invoker(SingleArityMethodsEntity.class);
        assertEquals(6, localCount(SingleArityMethodsEntity.class));

        int zeroArg = localIndex(SingleArityMethodsEntity.class, "zeroArg");
        int oneArg = localIndex(SingleArityMethodsEntity.class, "oneArg", String.class);
        int twoArg = localIndex(SingleArityMethodsEntity.class, "twoArg", String.class, String.class);
        int threeArg = localIndex(SingleArityMethodsEntity.class, "threeArg",
                String.class, String.class, String.class);
        int fourArg = localIndex(SingleArityMethodsEntity.class, "fourArg",
                String.class, String.class, String.class, String.class);
        int fiveArg = localIndex(SingleArityMethodsEntity.class, "fiveArg",
                String.class, String.class, String.class, String.class, String.class);
        assertEquals(6, Arrays.stream(new int[]{zeroArg, oneArg, twoArg, threeArg, fourArg, fiveArg})
                .distinct().count());

        assertIllegalIndex(() -> invoker.invoke(oneArg, entity));
        assertIllegalIndex(() -> invoker.invoke1(twoArg, entity, "value"));
        assertIllegalIndex(() -> invoker.invoke2(threeArg, entity, "a", "b"));
        assertIllegalIndex(() -> invoker.invoke3(fourArg, entity, "a", "b", "c"));
        assertIllegalIndex(() -> invoker.invoke4(fiveArg, entity, "a", "b", "c", "d"));
        assertIllegalIndex(() -> invoker.invoke5(zeroArg, entity, "a", "b", "c", "d", "e"));

        ExplodingMethodEntity explodingEntity = new ExplodingMethodEntity();
        RawMethodInvoker explodingInvoker = invoker(ExplodingMethodEntity.class);
        assertEquals(1, localCount(ExplodingMethodEntity.class));
        int soleIndex = localIndex(ExplodingMethodEntity.class, "boom");
        int invalidIndex = soleIndex + 1;
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> explodingInvoker.invoke(invalidIndex, explodingEntity, new Object[0]));
        assertEquals("Invalid method index: " + invalidIndex, error.getMessage());
    }

    /** EB-056：零参定长入口对参数个数不符方法的表现与本路径传零长数组的变长入口一致。 */
    @Test
    void eb056ZeroArgEntryMatchesEmptyArrayOnArgumentCountMismatch() {
        RawMethodInvoker invoker = a();
        int index = idx("addInt", int.class);
        RuntimeException zeroArgEntry = assertThrows(RuntimeException.class,
                () -> invoker.intInvoke(index, new MethodEntity()));
        RuntimeException emptyArrayEntry = assertThrows(RuntimeException.class,
                () -> invoker.intInvoke(index, new MethodEntity(), new Object[0]));
        assertEquals(emptyArrayEntry.getClass(), zeroArgEntry.getClass());
        assertEquals(emptyArrayEntry.getMessage(), zeroArgEntry.getMessage());
    }

    /** EB-057：零参定长入口返回类型不符抛 IllegalArgumentException。 */
    @Test
    void eb057ZeroArgEntryReturnTypeMismatch() {
        RawMethodInvoker invoker = a();
        assertThrows(IllegalArgumentException.class, () -> invoker.intInvoke(idx("getLong"), new MethodEntity()));
        assertThrows(IllegalArgumentException.class, () -> invoker.longInvoke(idx("getInt"), new MethodEntity()));
        assertThrows(IllegalArgumentException.class, () -> invoker.charInvoke(idx("getInt"), new MethodEntity()));
    }

    /** EB-058：该类没有该返回类型的方法时零参定长入口抛 IllegalArgumentException。 */
    @Test
    void eb058ZeroArgEntryNoMatchingReturnType() {
        ExplodingMethodEntity entity = new ExplodingMethodEntity();
        RawMethodInvoker explodingInvoker = invoker(ExplodingMethodEntity.class);
        int soleIndex = localIndex(ExplodingMethodEntity.class, "boom");
        assertThrows(IllegalArgumentException.class, () -> explodingInvoker.intInvoke(soleIndex, entity));

        RawMethodInvoker singleArityInvoker = invoker(SingleArityMethodsEntity.class);
        assertThrows(IllegalArgumentException.class, () -> singleArityInvoker.booleanInvoke(
                localIndex(SingleArityMethodsEntity.class, "zeroArg"), new SingleArityMethodsEntity()));
    }

    /** EB-059：零参定长入口实例为 null 抛 NullPointerException。 */
    @Test
    void eb059ZeroArgEntryNullInstance() {
        RawMethodInvoker invoker = a();
        assertThrows(NullPointerException.class, () -> invoker.intInvoke(idx("getInt"), null));
        assertThrows(NullPointerException.class, () -> invoker.charInvoke(idx("getChar"), null));
    }

    /** EB-060：零参定长入口负索引与越界索引抛 IllegalArgumentException，消息含原索引。 */
    @Test
    void eb060ZeroArgEntryIllegalIndex() {
        RawMethodInvoker invoker = a();
        int outOfRange = localCount(MethodEntity.class);
        for (int invalidIndex : new int[]{-1, outOfRange}) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> invoker.intInvoke(invalidIndex, new MethodEntity()));
            assertTrue(error.getMessage().contains(Integer.toString(invalidIndex)));
        }
    }

    /** EB-061：零参定长入口命中父类声明方法时，统一索引经局部索引换算后正确分派。 */
    @Test
    void eb061ZeroArgEntryRoutesParentDeclaration() {
        PrimitiveZeroArgChildEntity entity = new PrimitiveZeroArgChildEntity();
        int unifiedIndex = unifiedIndex(PrimitiveZeroArgChildEntity.class, "parentIntValue");
        int parentLocalIndex = localIndex(PrimitiveZeroArgParentEntity.class, "parentIntValue");
        assertEquals(1, unifiedIndex);
        assertEquals(0, parentLocalIndex);
        assertEquals(57, invoker(PrimitiveZeroArgParentEntity.class).intInvoke(parentLocalIndex, entity));
        assertEquals(57, accessors(PrimitiveZeroArgChildEntity.class).intInvoke(unifiedIndex, entity));
    }

    /** EB-062：受检异常原样抛出，与夹具暴露的实例同一，类型、消息与原因链不变。 */
    @Test
    void eb062CheckedExceptionPropagatesUnchanged() {
        ExplodingVariantsEntity entity = new ExplodingVariantsEntity();
        BusinessCheckedException thrown = assertThrows(BusinessCheckedException.class,
                () -> invoker(ExplodingVariantsEntity.class)
                        .invoke(localIndex(ExplodingVariantsEntity.class, "boomChecked"), entity));
        assertSame(entity.checkedInstance(), thrown);
        assertEquals("checked-boom", thrown.getMessage());
        assertNull(thrown.getCause());
    }
}
