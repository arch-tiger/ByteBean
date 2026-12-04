package com.github.archtiger.bytebean.core.invoker.field;

import com.github.archtiger.bytebean.core.FieldInvokerFactory;
import com.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link FieldVarHandleInvoker} 极端边界情况测试。
 * <p>
 * 依据 {@code docs/core/FieldInvoker测试用例.md} 第二部分（用例编号 {@code EB-xxx}），
 * 覆盖非法索引、类型不匹配、数值边界与特殊值、null 实例 / null 值、极端访问序列。
 * <p>
 * <b>已知实现差异（第 2.2 节）：</b>文档契约要求类型不匹配时统一抛出
 * {@link IllegalArgumentException}。当前 {@link FieldVarHandleInvoker} 的
 * {@code checkIndex} 仅校验索引边界、不做字段类型校验，因此第 2.2 节断言按文档
 * 严格书写（抛 {@code IllegalArgumentException}），实际运行会失败以暴露该实现缺陷；
 * 非法索引（第 2.1 节）、final 写入、null 处理与数值边界用例均与文档一致。
 */
class FieldVarHandleInvokerBoundaryTest {

    /** 目标类型字段总数（夹具 A 共 10 个字段）。 */
    private static final int FIELD_COUNT = 10;

    /** 夹具 A 实例。 */
    private AllTypesFieldTestEntity entity;

    /** 被测 VarHandle 访问器。 */
    private FieldVarHandleInvoker invoker;

    // 夹具 A 各字段索引
    private int booleanFieldIndex;
    private int byteFieldIndex;
    private int charFieldIndex;
    private int doubleFieldIndex;
    private int floatFieldIndex;
    private int intFieldIndex;
    private int integerFieldIndex;
    private int longFieldIndex;
    private int shortFieldIndex;
    private int stringFieldIndex;

    /**
     * 每个用例前重建夹具与访问器，并预解析全部字段索引。
     */
    @BeforeEach
    void setUp() {
        entity = new AllTypesFieldTestEntity();
        invoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        FieldInvokerFactory factory = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);

        booleanFieldIndex = factory.getFieldGetterIndex("booleanField");
        byteFieldIndex = factory.getFieldGetterIndex("byteField");
        charFieldIndex = factory.getFieldGetterIndex("charField");
        doubleFieldIndex = factory.getFieldGetterIndex("doubleField");
        floatFieldIndex = factory.getFieldGetterIndex("floatField");
        intFieldIndex = factory.getFieldGetterIndex("intField");
        integerFieldIndex = factory.getFieldGetterIndex("integerField");
        longFieldIndex = factory.getFieldGetterIndex("longField");
        shortFieldIndex = factory.getFieldGetterIndex("shortField");
        stringFieldIndex = factory.getFieldGetterIndex("stringField");
    }

    // ==================== 2.1 非法索引 ====================

    /**
     * EB-001：索引为 -1 时读 / 写（含全部基本类型方法）均抛 IllegalArgumentException。
     */
    @Test
    void eb001_negativeOneIndexThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.get(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.set(-1, entity, 1));
        assertThrows(IllegalArgumentException.class, () -> invoker.getByte(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.getShort(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.getInt(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.getLong(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.getFloat(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.getDouble(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.getBoolean(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.getChar(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.setByte(-1, entity, (byte) 1));
        assertThrows(IllegalArgumentException.class, () -> invoker.setShort(-1, entity, (short) 1));
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(-1, entity, 1));
        assertThrows(IllegalArgumentException.class, () -> invoker.setLong(-1, entity, 1L));
        assertThrows(IllegalArgumentException.class, () -> invoker.setFloat(-1, entity, 1.0f));
        assertThrows(IllegalArgumentException.class, () -> invoker.setDouble(-1, entity, 1.0));
        assertThrows(IllegalArgumentException.class, () -> invoker.setBoolean(-1, entity, true));
        assertThrows(IllegalArgumentException.class, () -> invoker.setChar(-1, entity, 'A'));
    }

    /**
     * EB-002：索引等于字段总数（越界）时读 / 写均抛 IllegalArgumentException。
     */
    @Test
    void eb002_indexEqualsFieldCountThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.get(FIELD_COUNT, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.set(FIELD_COUNT, entity, 1));
        assertThrows(IllegalArgumentException.class, () -> invoker.getInt(FIELD_COUNT, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(FIELD_COUNT, entity, 1));
    }

    /**
     * EB-003：索引为 Integer.MIN_VALUE 时读取抛 IllegalArgumentException。
     */
    @Test
    void eb003_minIntegerIndexThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.get(Integer.MIN_VALUE, entity));
    }

    /**
     * EB-004：索引为 Integer.MAX_VALUE 时读取抛 IllegalArgumentException。
     */
    @Test
    void eb004_maxIntegerIndexThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.get(Integer.MAX_VALUE, entity));
    }

    /**
     * EB-005：越界访问的异常类型为 IllegalArgumentException，而不是 IndexOutOfBoundsException。
     */
    @Test
    void eb005_exceptionTypeIsIllegalArgumentNotIndexOutOfBounds() {
        Throwable ex = assertThrows(IllegalArgumentException.class, () -> invoker.get(FIELD_COUNT, entity));
        assertFalse(ex instanceof IndexOutOfBoundsException);
    }

    /**
     * EB-006：越界异常消息非空且包含索引信息。
     */
    @Test
    void eb006_exceptionMessageContainsIndex() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> invoker.get(FIELD_COUNT, entity));
        assertNotNull(ex.getMessage());
        assertFalse(ex.getMessage().isEmpty());
        assertTrue(ex.getMessage().contains(String.valueOf(FIELD_COUNT)));
    }

    // ==================== 2.2 类型不匹配 ====================
    // 注意：本节按文档契约断言 IllegalArgumentException；当前 VarHandle 实现未做字段类型校验，
    // 下列用例预期失败，用于暴露实现缺陷（用户确认严格按文档断言）。

    /**
     * EB-007：getInt 访问 byte 字段抛 IllegalArgumentException（当前实现可能静默取值）。
     */
    @Test
    void eb007_getIntOnByteFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.getInt(byteFieldIndex, entity));
    }

    /**
     * EB-008：getByte 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb008_getByteOnIntFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.getByte(intFieldIndex, entity));
    }

    /**
     * EB-009：getShort 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb009_getShortOnIntFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.getShort(intFieldIndex, entity));
    }

    /**
     * EB-010：getLong 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb010_getLongOnIntFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.getLong(intFieldIndex, entity));
    }

    /**
     * EB-011：getFloat 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb011_getFloatOnIntFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.getFloat(intFieldIndex, entity));
    }

    /**
     * EB-012：getDouble 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb012_getDoubleOnIntFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.getDouble(intFieldIndex, entity));
    }

    /**
     * EB-013：getBoolean 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb013_getBooleanOnIntFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.getBoolean(intFieldIndex, entity));
    }

    /**
     * EB-014：getChar 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb014_getCharOnIntFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.getChar(intFieldIndex, entity));
    }

    /**
     * EB-015：专用 API 访问引用类型字段（stringField）抛 IllegalArgumentException。
     */
    @Test
    void eb015_primitiveGetterOnReferenceFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.getInt(stringFieldIndex, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.getBoolean(stringFieldIndex, entity));
        assertThrows(IllegalArgumentException.class, () -> invoker.getDouble(stringFieldIndex, entity));
    }

    /**
     * EB-016：setInt 访问非 int 字段（byteField / stringField）抛 IllegalArgumentException。
     */
    @Test
    void eb016_setIntOnNonIntFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(byteFieldIndex, entity, 1));
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(stringFieldIndex, entity, 1));
    }

    /**
     * EB-017：setByte 访问非 byte 字段（intField / stringField）抛 IllegalArgumentException。
     */
    @Test
    void eb017_setByteOnNonByteFieldThrows() {
        assertThrows(IllegalArgumentException.class, () -> invoker.setByte(intFieldIndex, entity, (byte) 1));
        assertThrows(IllegalArgumentException.class, () -> invoker.setByte(stringFieldIndex, entity, (byte) 1));
    }

    /**
     * EB-018：各基本类型 setX 用错误类型访问时均抛 IllegalArgumentException。
     */
    @Test
    void eb018_allPrimitiveSettersOnWrongTypeThrow() {
        assertThrows(IllegalArgumentException.class, () -> invoker.setShort(intFieldIndex, entity, (short) 1));
        assertThrows(IllegalArgumentException.class, () -> invoker.setLong(intFieldIndex, entity, 1L));
        assertThrows(IllegalArgumentException.class, () -> invoker.setFloat(intFieldIndex, entity, 1.0f));
        assertThrows(IllegalArgumentException.class, () -> invoker.setDouble(intFieldIndex, entity, 1.0));
        assertThrows(IllegalArgumentException.class, () -> invoker.setBoolean(intFieldIndex, entity, true));
        assertThrows(IllegalArgumentException.class, () -> invoker.setChar(intFieldIndex, entity, 'A'));
    }

    // ==================== 2.3 数值边界与特殊值 ====================

    /**
     * EB-019：byte 边界（最小值、最大值、0、-1）往返一致。
     */
    @Test
    void eb019_byteBoundaries() {
        byte[] values = {Byte.MIN_VALUE, Byte.MAX_VALUE, (byte) 0, (byte) -1};
        for (byte value : values) {
            invoker.setByte(byteFieldIndex, entity, value);
            assertEquals(value, invoker.getByte(byteFieldIndex, entity));
        }
    }

    /**
     * EB-020：short 边界（最小值、最大值、0、-1）往返一致。
     */
    @Test
    void eb020_shortBoundaries() {
        short[] values = {Short.MIN_VALUE, Short.MAX_VALUE, (short) 0, (short) -1};
        for (short value : values) {
            invoker.setShort(shortFieldIndex, entity, value);
            assertEquals(value, invoker.getShort(shortFieldIndex, entity));
        }
    }

    /**
     * EB-021：int 边界（最小值、最大值、0、-1）往返一致。
     */
    @Test
    void eb021_intBoundaries() {
        int[] values = {Integer.MIN_VALUE, Integer.MAX_VALUE, 0, -1};
        for (int value : values) {
            invoker.setInt(intFieldIndex, entity, value);
            assertEquals(value, invoker.getInt(intFieldIndex, entity));
        }
    }

    /**
     * EB-022：long 边界（最小值、最大值、0、-1）往返一致。
     */
    @Test
    void eb022_longBoundaries() {
        long[] values = {Long.MIN_VALUE, Long.MAX_VALUE, 0L, -1L};
        for (long value : values) {
            invoker.setLong(longFieldIndex, entity, value);
            assertEquals(value, invoker.getLong(longFieldIndex, entity));
        }
    }

    /**
     * EB-023：float 极值（最小正数、最大有限值）往返一致。
     */
    @Test
    void eb023_floatExtremes() {
        invoker.setFloat(floatFieldIndex, entity, Float.MIN_VALUE);
        assertEquals(Float.MIN_VALUE, invoker.getFloat(floatFieldIndex, entity));

        invoker.setFloat(floatFieldIndex, entity, Float.MAX_VALUE);
        assertEquals(Float.MAX_VALUE, invoker.getFloat(floatFieldIndex, entity));
    }

    /**
     * EB-024：float 正负无穷往返，且符号正确。
     */
    @Test
    void eb024_floatInfinity() {
        invoker.setFloat(floatFieldIndex, entity, Float.POSITIVE_INFINITY);
        assertTrue(Float.isInfinite(invoker.getFloat(floatFieldIndex, entity)));
        assertTrue(invoker.getFloat(floatFieldIndex, entity) > 0);

        invoker.setFloat(floatFieldIndex, entity, Float.NEGATIVE_INFINITY);
        assertTrue(Float.isInfinite(invoker.getFloat(floatFieldIndex, entity)));
        assertTrue(invoker.getFloat(floatFieldIndex, entity) < 0);
    }

    /**
     * EB-025：float NaN 往返判为 NaN。
     */
    @Test
    void eb025_floatNaN() {
        invoker.setFloat(floatFieldIndex, entity, Float.NaN);
        assertTrue(Float.isNaN(invoker.getFloat(floatFieldIndex, entity)));
    }

    /**
     * EB-026：float 0.0 / -0.0 / 最小规格化数按位一致（含 -0.0 符号）。
     */
    @Test
    void eb026_floatZeroAndMinNormal() {
        invoker.setFloat(floatFieldIndex, entity, 0.0f);
        assertEquals(0.0f, invoker.getFloat(floatFieldIndex, entity));

        invoker.setFloat(floatFieldIndex, entity, -0.0f);
        // 使用 Float.compare 语义断言，可区分 0.0 与 -0.0
        assertEquals(-0.0f, invoker.getFloat(floatFieldIndex, entity));

        invoker.setFloat(floatFieldIndex, entity, Float.MIN_NORMAL);
        assertEquals(Float.MIN_NORMAL, invoker.getFloat(floatFieldIndex, entity));
    }

    /**
     * EB-027：double 全量特殊值（最小 / 最大值、正负无穷、NaN、正负零、最小规格化数）。
     */
    @Test
    void eb027_doubleAllSpecialValues() {
        invoker.setDouble(doubleFieldIndex, entity, Double.MIN_VALUE);
        assertEquals(Double.MIN_VALUE, invoker.getDouble(doubleFieldIndex, entity));

        invoker.setDouble(doubleFieldIndex, entity, Double.MAX_VALUE);
        assertEquals(Double.MAX_VALUE, invoker.getDouble(doubleFieldIndex, entity));

        invoker.setDouble(doubleFieldIndex, entity, Double.POSITIVE_INFINITY);
        assertTrue(Double.isInfinite(invoker.getDouble(doubleFieldIndex, entity)));
        assertTrue(invoker.getDouble(doubleFieldIndex, entity) > 0);

        invoker.setDouble(doubleFieldIndex, entity, Double.NEGATIVE_INFINITY);
        assertTrue(Double.isInfinite(invoker.getDouble(doubleFieldIndex, entity)));
        assertTrue(invoker.getDouble(doubleFieldIndex, entity) < 0);

        invoker.setDouble(doubleFieldIndex, entity, Double.NaN);
        assertTrue(Double.isNaN(invoker.getDouble(doubleFieldIndex, entity)));

        invoker.setDouble(doubleFieldIndex, entity, 0.0);
        assertEquals(0.0, invoker.getDouble(doubleFieldIndex, entity));

        invoker.setDouble(doubleFieldIndex, entity, -0.0);
        assertEquals(-0.0, invoker.getDouble(doubleFieldIndex, entity));

        invoker.setDouble(doubleFieldIndex, entity, Double.MIN_NORMAL);
        assertEquals(Double.MIN_NORMAL, invoker.getDouble(doubleFieldIndex, entity));
    }

    /**
     * EB-028：char 边界（最小值、最大值、\u0000）往返一致。
     */
    @Test
    void eb028_charBoundaries() {
        char[] values = {Character.MIN_VALUE, Character.MAX_VALUE, '\u0000'};
        for (char value : values) {
            invoker.setChar(charFieldIndex, entity, value);
            assertEquals(value, invoker.getChar(charFieldIndex, entity));
        }
    }

    /**
     * EB-029：char Unicode（'中'、\uFFFF、\u1234）往返一致。
     */
    @Test
    void eb029_charUnicode() {
        char[] values = {'中', '\uFFFF', '\u1234'};
        for (char value : values) {
            invoker.setChar(charFieldIndex, entity, value);
            assertEquals(value, invoker.getChar(charFieldIndex, entity));
        }
    }

    /**
     * EB-030：boolean 两态往返一致。
     */
    @Test
    void eb030_booleanBothStates() {
        invoker.setBoolean(booleanFieldIndex, entity, true);
        assertTrue(invoker.getBoolean(booleanFieldIndex, entity));

        invoker.setBoolean(booleanFieldIndex, entity, false);
        assertFalse(invoker.getBoolean(booleanFieldIndex, entity));
    }

    /**
     * EB-031：String 空串与单空格往返一致。
     */
    @Test
    void eb031_stringEmptyAndBlank() {
        invoker.set(stringFieldIndex, entity, "");
        assertEquals("", invoker.get(stringFieldIndex, entity));

        invoker.set(stringFieldIndex, entity, " ");
        assertEquals(" ", invoker.get(stringFieldIndex, entity));
    }

    /**
     * EB-032：String 特殊字符（换行、制表、反斜杠、双引号）往返一致，无转义。
     */
    @Test
    void eb032_stringSpecialCharacters() {
        String[] values = {"\n", "\t", "\\", "\""};
        for (String value : values) {
            invoker.set(stringFieldIndex, entity, value);
            assertEquals(value, invoker.get(stringFieldIndex, entity));
        }
    }

    /**
     * EB-033：String 中文与字面文本 "null" 往返一致。
     */
    @Test
    void eb033_stringChineseAndLiteralNull() {
        invoker.set(stringFieldIndex, entity, "中文");
        assertEquals("中文", invoker.get(stringFieldIndex, entity));

        invoker.set(stringFieldIndex, entity, "null");
        assertEquals("null", invoker.get(stringFieldIndex, entity));
    }

    /**
     * EB-034：Integer 装箱边界（最小值、最大值、0、-1）往返一致且类型为 Integer。
     */
    @Test
    void eb034_integerBoxingBoundaries() {
        Integer[] values = {Integer.MIN_VALUE, Integer.MAX_VALUE, 0, -1};
        for (Integer value : values) {
            invoker.set(integerFieldIndex, entity, value);
            Object result = invoker.get(integerFieldIndex, entity);
            assertEquals(value, result);
            assertInstanceOf(Integer.class, result);
        }
    }

    // ==================== 2.4 null 实例与 null 值 ====================

    /**
     * EB-035：读引用字段时实例为 null，抛 NullPointerException。
     */
    @Test
    void eb035_readReferenceFieldWithNullInstance() {
        assertThrows(NullPointerException.class, () -> invoker.get(stringFieldIndex, null));
    }

    /**
     * EB-036：读基本类型字段时实例为 null，抛 NullPointerException。
     */
    @Test
    void eb036_readPrimitiveFieldWithNullInstance() {
        assertThrows(NullPointerException.class, () -> invoker.get(intFieldIndex, null));
    }

    /**
     * EB-037：写引用字段时实例为 null，抛 NullPointerException。
     */
    @Test
    void eb037_writeReferenceFieldWithNullInstance() {
        assertThrows(NullPointerException.class, () -> invoker.set(stringFieldIndex, null, "value"));
    }

    /**
     * EB-038：写基本类型字段时实例为 null，抛 NullPointerException。
     */
    @Test
    void eb038_writePrimitiveFieldWithNullInstance() {
        assertThrows(NullPointerException.class, () -> invoker.setInt(intFieldIndex, null, 1));
    }

    /**
     * EB-039：向基本类型字段以 Object 形式写入 null，拆箱失败抛 NullPointerException。
     */
    @Test
    void eb039_writeNullToPrimitiveFieldThrows() {
        assertThrows(NullPointerException.class, () -> invoker.set(intFieldIndex, entity, null));
    }

    /**
     * EB-040：向引用字段写入 null 正常，读回 null。
     */
    @Test
    void eb040_writeNullToReferenceFieldIsAllowed() {
        invoker.set(stringFieldIndex, entity, null);
        assertNull(invoker.get(stringFieldIndex, entity));
    }

    // ==================== 2.5 极端访问序列 ====================

    /**
     * EB-041：高强度连续读写 1000 次，每次读回值与当次写入值一致。
     */
    @Test
    void eb041_highIntensityLoop1000() {
        for (int i = 0; i < 1000; i++) {
            invoker.setInt(intFieldIndex, entity, i);
            assertEquals(i, invoker.getInt(intFieldIndex, entity));
        }
    }

    /**
     * EB-042：超高强度连续读写 10000 次，每次读回值与当次写入值一致。
     */
    @Test
    void eb042_highIntensityLoop10000() {
        for (int i = 0; i < 10000; i++) {
            invoker.setInt(intFieldIndex, entity, i);
            assertEquals(i, invoker.getInt(intFieldIndex, entity));
        }
    }

    /**
     * EB-043：重复写入相同值 100 次，每次读回值一致。
     */
    @Test
    void eb043_repeatedSameValue() {
        for (int i = 0; i < 100; i++) {
            invoker.setInt(intFieldIndex, entity, 42);
            assertEquals(42, invoker.getInt(intFieldIndex, entity));
        }
    }

    /**
     * EB-044：全字段顺序写入后按顺序读取，每字段读回值正确。
     */
    @Test
    void eb044_allFieldsSequential() {
        invoker.setBoolean(booleanFieldIndex, entity, true);
        invoker.setByte(byteFieldIndex, entity, (byte) 1);
        invoker.setChar(charFieldIndex, entity, 'C');
        invoker.setDouble(doubleFieldIndex, entity, 6.0);
        invoker.setFloat(floatFieldIndex, entity, 5.0f);
        invoker.setInt(intFieldIndex, entity, 3);
        invoker.setLong(longFieldIndex, entity, 4L);
        invoker.setShort(shortFieldIndex, entity, (short) 2);
        invoker.set(integerFieldIndex, entity, 999);
        invoker.set(stringFieldIndex, entity, "str");

        assertTrue(invoker.getBoolean(booleanFieldIndex, entity));
        assertEquals((byte) 1, invoker.getByte(byteFieldIndex, entity));
        assertEquals('C', invoker.getChar(charFieldIndex, entity));
        assertEquals(6.0, invoker.getDouble(doubleFieldIndex, entity), 0.000001);
        assertEquals(5.0f, invoker.getFloat(floatFieldIndex, entity), 0.0001f);
        assertEquals(3, invoker.getInt(intFieldIndex, entity));
        assertEquals(4L, invoker.getLong(longFieldIndex, entity));
        assertEquals((short) 2, invoker.getShort(shortFieldIndex, entity));
        assertEquals(999, invoker.get(integerFieldIndex, entity));
        assertEquals("str", invoker.get(stringFieldIndex, entity));
    }

    /**
     * EB-045：全字段逆序写入后按逆序读取，每字段读回值正确。
     */
    @Test
    void eb045_allFieldsReverse() {
        invoker.set(stringFieldIndex, entity, "str");
        invoker.set(integerFieldIndex, entity, 999);
        invoker.setShort(shortFieldIndex, entity, (short) 2);
        invoker.setLong(longFieldIndex, entity, 4L);
        invoker.setInt(intFieldIndex, entity, 3);
        invoker.setFloat(floatFieldIndex, entity, 5.0f);
        invoker.setDouble(doubleFieldIndex, entity, 6.0);
        invoker.setChar(charFieldIndex, entity, 'C');
        invoker.setByte(byteFieldIndex, entity, (byte) 1);
        invoker.setBoolean(booleanFieldIndex, entity, true);

        assertEquals("str", invoker.get(stringFieldIndex, entity));
        assertEquals(999, invoker.get(integerFieldIndex, entity));
        assertEquals((short) 2, invoker.getShort(shortFieldIndex, entity));
        assertEquals(4L, invoker.getLong(longFieldIndex, entity));
        assertEquals(3, invoker.getInt(intFieldIndex, entity));
        assertEquals(5.0f, invoker.getFloat(floatFieldIndex, entity), 0.0001f);
        assertEquals(6.0, invoker.getDouble(doubleFieldIndex, entity), 0.000001);
        assertEquals('C', invoker.getChar(charFieldIndex, entity));
        assertEquals((byte) 1, invoker.getByte(byteFieldIndex, entity));
        assertTrue(invoker.getBoolean(booleanFieldIndex, entity));
    }

    /**
     * EB-046：多字段交替访问，intField 与 stringField 互不干扰。
     */
    @Test
    void eb046_alternatingFields() {
        invoker.setInt(intFieldIndex, entity, 1);
        invoker.set(stringFieldIndex, entity, "A");
        assertEquals(1, invoker.getInt(intFieldIndex, entity));
        assertEquals("A", invoker.get(stringFieldIndex, entity));

        invoker.setInt(intFieldIndex, entity, 2);
        invoker.set(stringFieldIndex, entity, "B");
        assertEquals(2, invoker.getInt(intFieldIndex, entity));
        assertEquals("B", invoker.get(stringFieldIndex, entity));
    }

    /**
     * EB-047：多实例相互独立，同一访问器对两个实例分别写入不同值互不影响。
     */
    @Test
    void eb047_multipleInstancesAreIndependent() {
        AllTypesFieldTestEntity first = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity second = new AllTypesFieldTestEntity();

        invoker.setInt(intFieldIndex, first, 100);
        invoker.setInt(intFieldIndex, second, 200);

        assertEquals(100, invoker.getInt(intFieldIndex, first));
        assertEquals(200, invoker.getInt(intFieldIndex, second));
    }
}
