package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.EmptyFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.FinalFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.OuterEntity;
import io.github.archtiger.bytebean.core.fixtures.field.SameNameDiffTypeChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.SameNameDiffTypeParentEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ThresholdFieldsEntity;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link FieldByteCodeInvoker} 极端边界情况测试（字节码路径镜像文件）。
 * <p>
 * 依据 {@code docs/core/测试用例/FieldInvoker测试用例.md} 第二部分（用例编号 {@code EB-xxx}），
 * 覆盖非法索引、特化入口类型不匹配、通用入口值类型不兼容、数值与字符极值、
 * null 实例 / null 值、极端访问序列、阈值与索引空间边界。
 * 本文件与 Handle 路径镜像文件承载同一组 EB-001 ~ EB-056 用例。
 * <p>
 * 字节码路径在类型不匹配、非法索引、final 写入时统一抛 {@link IllegalArgumentException}，
 * 因此本文件全部用例均按文档契约断言异常类型。
 */
class FieldByteCodeInvokerBoundaryTest {

    /**
     * 目标类型字段总数（夹具 A 共 10 个字段）。
     */
    private static final int FIELD_COUNT = 10;

    /**
     * 夹具 A 实例。
     */
    private AllTypesFieldTestEntity entity;

    /**
     * 被测字节码访问器。
     */
    private FieldByteCodeInvoker invoker;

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
     * <p>
     * 夹具 A 字段为包私有的 10 个字段，索引按「类层级 → 类型描述符 → 字段名」分配为 0..9。
     */
    @BeforeEach
    void setUp() {
        entity = new AllTypesFieldTestEntity();
        invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();

        booleanFieldIndex = factory.getterIndexOfName("booleanField");
        byteFieldIndex = factory.getterIndexOfName("byteField");
        charFieldIndex = factory.getterIndexOfName("charField");
        doubleFieldIndex = factory.getterIndexOfName("doubleField");
        floatFieldIndex = factory.getterIndexOfName("floatField");
        intFieldIndex = factory.getterIndexOfName("intField");
        integerFieldIndex = factory.getterIndexOfName("integerField");
        longFieldIndex = factory.getterIndexOfName("longField");
        shortFieldIndex = factory.getterIndexOfName("shortField");
        stringFieldIndex = factory.getterIndexOfName("stringField");
    }

    /**
     * 断言非法索引类错误按约定抛出 IllegalArgumentException，消息为 {@code Invalid field index: <index>}。
     *
     * @param operation 触发读写的调用
     * @param index     预期出现在消息中的索引
     */
    private static void assertInvalidFieldIndex(Executable operation, int index) {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, operation);
        assertEquals("Invalid field index: " + index, ex.getMessage(), "异常消息应使用约定格式");
    }

    // ==================== 4.1 非法索引（EB-001 ~ EB-006） ====================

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
        assertFalse(ex instanceof IndexOutOfBoundsException, "异常类型不应是 IndexOutOfBoundsException");
    }

    /**
     * EB-006：越界异常消息非空且包含索引值（本路径消息为 "Invalid field index: 10"）。
     */
    @Test
    void eb006_exceptionMessageContainsIndex() {
        assertInvalidFieldIndex(() -> invoker.get(FIELD_COUNT, entity), FIELD_COUNT);
    }

    // ==================== 4.2 特化入口的字段类型不匹配（EB-007 ~ EB-018） ====================

    /**
     * EB-007：getInt 访问 byte 字段抛 IllegalArgumentException（非法索引类错误）。
     */
    @Test
    void eb007_getIntOnByteFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getInt(byteFieldIndex, entity), byteFieldIndex);
    }

    /**
     * EB-008：getByte 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb008_getByteOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getByte(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-009：getShort 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb009_getShortOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getShort(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-010：getLong 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb010_getLongOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getLong(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-011：getFloat 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb011_getFloatOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getFloat(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-012：getDouble 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb012_getDoubleOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getDouble(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-013：getBoolean 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb013_getBooleanOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getBoolean(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-014：getChar 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb014_getCharOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getChar(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-015：专用 API 访问引用类型字段（stringField）抛 IllegalArgumentException。
     */
    @Test
    void eb015_primitiveGetterOnReferenceFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getInt(stringFieldIndex, entity), stringFieldIndex);
        assertInvalidFieldIndex(() -> invoker.getBoolean(stringFieldIndex, entity), stringFieldIndex);
        assertInvalidFieldIndex(() -> invoker.getDouble(stringFieldIndex, entity), stringFieldIndex);
    }

    /**
     * EB-016：setInt 访问非 int 字段（byteField / stringField）抛 IllegalArgumentException。
     */
    @Test
    void eb016_setIntOnNonIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.setInt(byteFieldIndex, entity, 1), byteFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setInt(stringFieldIndex, entity, 1), stringFieldIndex);
    }

    /**
     * EB-017：setByte 访问非 byte 字段（intField / stringField）抛 IllegalArgumentException。
     */
    @Test
    void eb017_setByteOnNonByteFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.setByte(intFieldIndex, entity, (byte) 1), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setByte(stringFieldIndex, entity, (byte) 1), stringFieldIndex);
    }

    /**
     * EB-018：对 intField 逐一用 setShort / setLong / setFloat / setDouble / setBoolean / setChar
     * 访问，均抛 IllegalArgumentException。
     */
    @Test
    void eb018_allPrimitiveSettersOnWrongTypeThrow() {
        assertInvalidFieldIndex(() -> invoker.setShort(intFieldIndex, entity, (short) 1), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setLong(intFieldIndex, entity, 1L), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setFloat(intFieldIndex, entity, 1.0f), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setDouble(intFieldIndex, entity, 1.0), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setBoolean(intFieldIndex, entity, true), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setChar(intFieldIndex, entity, 'A'), intFieldIndex);
    }

    /**
     * EB-056：特化入口写入不可写字段且类型不符时，不可写优先。
     * <p>
     * 夹具 E 的 {@code finalField} 为 final int，用 {@code setLong} 写入同时命中
     * 「字段不可写」与「特化类型不符」，按校验顺序（boundary → 不可写 → 特化类型）
     * 应报不可写消息。
     */
    @Test
    void eb056_notWritableTakesPrecedenceOverTypeMismatch() {
        FieldByteCodeInvoker finalInvoker = FieldByteCodeInvoker.of(FinalFieldEntity.class);
        FinalFieldEntity finalEntity = new FinalFieldEntity();
        int index = Objects.requireNonNull(FieldAccessors.of(FinalFieldEntity.class)).value()
                .getterIndexOfName("finalField");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> finalInvoker.setLong(index, finalEntity, 1L));
        assertEquals("Cannot write field at index: " + index, ex.getMessage(), "不可写应优先于类型不符");
        assertEquals(100, finalInvoker.getInt(index, finalEntity), "写入被拒后字段值应保持 100");
    }

    // ==================== 4.3 通用入口的值类型不兼容（EB-052 ~ EB-053） ====================

    /**
     * EB-052：向基本类型字段写入类型不兼容的值。
     * <p>
     * 通用入口 {@code set} 不约束字段类型，对 intField 写入 String 时
     * 由 JVM 强制转换失败抛 ClassCastException。
     */
    @Test
    void eb052_incompatibleValueOnPrimitiveFieldThrows() {
        assertThrows(ClassCastException.class,
                () -> invoker.set(intFieldIndex, entity, "not-an-Integer"));
        assertEquals(0, entity.getIntField(), "拦截后基本类型字段值不应被修改");
    }

    /**
     * EB-053：向引用类型字段写入类型不兼容的值。
     * <p>
     * 对 stringField 写入 Integer 时由 JVM 强制转换失败抛 ClassCastException。
     */
    @Test
    void eb053_incompatibleValueOnReferenceFieldThrows() {
        assertThrows(ClassCastException.class,
                () -> invoker.set(stringFieldIndex, entity, 123));
        assertNull(entity.getStringField(), "拦截后引用字段值不应被修改");
    }

    // ==================== 4.4 数值与字符极值（EB-019 ~ EB-034） ====================

    /**
     * EB-019：byte 边界（最小值、最大值、0、-1）往返一致。
     */
    @Test
    void eb019_byteBoundaries() {
        byte[] values = {Byte.MIN_VALUE, Byte.MAX_VALUE, (byte) 0, (byte) -1};
        for (byte value : values) {
            invoker.setByte(byteFieldIndex, entity, value);
            assertEquals(value, invoker.getByte(byteFieldIndex, entity), "byte 边界值读回应一致");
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
            assertEquals(value, invoker.getShort(shortFieldIndex, entity), "short 边界值读回应一致");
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
            assertEquals(value, invoker.getInt(intFieldIndex, entity), "int 边界值读回应一致");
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
            assertEquals(value, invoker.getLong(longFieldIndex, entity), "long 边界值读回应一致");
        }
    }

    /**
     * EB-023：float 极值（最小正数 Float.MIN_VALUE、最大有限值 Float.MAX_VALUE）往返一致。
     */
    @Test
    void eb023_floatExtremes() {
        invoker.setFloat(floatFieldIndex, entity, Float.MIN_VALUE);
        assertEquals(Float.MIN_VALUE, invoker.getFloat(floatFieldIndex, entity), "最小正数读回应一致");

        invoker.setFloat(floatFieldIndex, entity, Float.MAX_VALUE);
        assertEquals(Float.MAX_VALUE, invoker.getFloat(floatFieldIndex, entity), "最大有限值读回应一致");
    }

    /**
     * EB-024：float 正负无穷往返，判定为无穷且符号正确。
     */
    @Test
    void eb024_floatInfinity() {
        invoker.setFloat(floatFieldIndex, entity, Float.POSITIVE_INFINITY);
        assertTrue(Float.isInfinite(invoker.getFloat(floatFieldIndex, entity)), "应读回无穷");
        assertTrue(invoker.getFloat(floatFieldIndex, entity) > 0, "正无穷符号应为正");

        invoker.setFloat(floatFieldIndex, entity, Float.NEGATIVE_INFINITY);
        assertTrue(Float.isInfinite(invoker.getFloat(floatFieldIndex, entity)), "应读回无穷");
        assertTrue(invoker.getFloat(floatFieldIndex, entity) < 0, "负无穷符号应为负");
    }

    /**
     * EB-025：float NaN 往返判为 NaN。
     */
    @Test
    void eb025_floatNaN() {
        invoker.setFloat(floatFieldIndex, entity, Float.NaN);
        assertTrue(Float.isNaN(invoker.getFloat(floatFieldIndex, entity)), "应读回 NaN");
    }

    /**
     * EB-026：float 0.0 / -0.0 / 最小规格化数按 Float.compare 语义一致（可区分 -0.0 与 0.0）。
     */
    @Test
    void eb026_floatZeroAndMinNormal() {
        invoker.setFloat(floatFieldIndex, entity, 0.0f);
        assertEquals(0.0f, invoker.getFloat(floatFieldIndex, entity), "0.0 读回应一致");

        invoker.setFloat(floatFieldIndex, entity, -0.0f);
        // assertEquals 对 float 采用 Float.compare 语义，可区分 -0.0 与 0.0
        assertEquals(-0.0f, invoker.getFloat(floatFieldIndex, entity), "-0.0 读回应保持符号");

        invoker.setFloat(floatFieldIndex, entity, Float.MIN_NORMAL);
        assertEquals(Float.MIN_NORMAL, invoker.getFloat(floatFieldIndex, entity), "最小规格化数读回应一致");
    }

    /**
     * EB-027：double 全量特殊值。
     * <p>
     * 最小 / 最大值、正负零、最小规格化数按 Double.compare 语义一致；
     * NaN / 无穷按判定方法断言且符号正确。
     */
    @Test
    void eb027_doubleAllSpecialValues() {
        invoker.setDouble(doubleFieldIndex, entity, Double.MIN_VALUE);
        assertEquals(Double.MIN_VALUE, invoker.getDouble(doubleFieldIndex, entity), "最小正数读回应一致");

        invoker.setDouble(doubleFieldIndex, entity, Double.MAX_VALUE);
        assertEquals(Double.MAX_VALUE, invoker.getDouble(doubleFieldIndex, entity), "最大有限值读回应一致");

        invoker.setDouble(doubleFieldIndex, entity, Double.POSITIVE_INFINITY);
        assertTrue(Double.isInfinite(invoker.getDouble(doubleFieldIndex, entity)), "应读回无穷");
        assertTrue(invoker.getDouble(doubleFieldIndex, entity) > 0, "正无穷符号应为正");

        invoker.setDouble(doubleFieldIndex, entity, Double.NEGATIVE_INFINITY);
        assertTrue(Double.isInfinite(invoker.getDouble(doubleFieldIndex, entity)), "应读回无穷");
        assertTrue(invoker.getDouble(doubleFieldIndex, entity) < 0, "负无穷符号应为负");

        invoker.setDouble(doubleFieldIndex, entity, Double.NaN);
        assertTrue(Double.isNaN(invoker.getDouble(doubleFieldIndex, entity)), "应读回 NaN");

        invoker.setDouble(doubleFieldIndex, entity, 0.0);
        assertEquals(0.0, invoker.getDouble(doubleFieldIndex, entity), "0.0 读回应一致");

        invoker.setDouble(doubleFieldIndex, entity, -0.0);
        assertEquals(-0.0, invoker.getDouble(doubleFieldIndex, entity), "-0.0 读回应保持符号");

        invoker.setDouble(doubleFieldIndex, entity, Double.MIN_NORMAL);
        assertEquals(Double.MIN_NORMAL, invoker.getDouble(doubleFieldIndex, entity), "最小规格化数读回应一致");
    }

    /**
     * EB-028：char 边界（最小值、最大值、\u0000）往返一致。
     */
    @Test
    void eb028_charBoundaries() {
        char[] values = {Character.MIN_VALUE, Character.MAX_VALUE, '\u0000'};
        for (char value : values) {
            invoker.setChar(charFieldIndex, entity, value);
            assertEquals(value, invoker.getChar(charFieldIndex, entity), "char 边界值读回应一致");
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
            assertEquals(value, invoker.getChar(charFieldIndex, entity), "Unicode 字符读回应一致");
        }
    }

    /**
     * EB-030：boolean 两态（true、false）往返一致。
     */
    @Test
    void eb030_booleanBothStates() {
        invoker.setBoolean(booleanFieldIndex, entity, true);
        assertTrue(invoker.getBoolean(booleanFieldIndex, entity), "true 读回应一致");

        invoker.setBoolean(booleanFieldIndex, entity, false);
        assertFalse(invoker.getBoolean(booleanFieldIndex, entity), "false 读回应一致");
    }

    /**
     * EB-031：String 空串与单空格往返一致。
     */
    @Test
    void eb031_stringEmptyAndBlank() {
        invoker.set(stringFieldIndex, entity, "");
        assertEquals("", invoker.get(stringFieldIndex, entity), "空串读回应一致");

        invoker.set(stringFieldIndex, entity, " ");
        assertEquals(" ", invoker.get(stringFieldIndex, entity), "单空格读回应一致");
    }

    /**
     * EB-032：String 特殊字符（换行、制表、反斜杠、双引号）往返一致，无转义。
     */
    @Test
    void eb032_stringSpecialCharacters() {
        String[] values = {"\n", "\t", "\\", "\""};
        for (String value : values) {
            invoker.set(stringFieldIndex, entity, value);
            assertEquals(value, invoker.get(stringFieldIndex, entity), "特殊字符读回应一致");
        }
    }

    /**
     * EB-033：String 中文与字面文本 "null" 往返一致（与 null 值区分）。
     */
    @Test
    void eb033_stringChineseAndLiteralNull() {
        invoker.set(stringFieldIndex, entity, "中文");
        assertEquals("中文", invoker.get(stringFieldIndex, entity), "中文读回应一致");

        invoker.set(stringFieldIndex, entity, "null");
        assertEquals("null", invoker.get(stringFieldIndex, entity), "字面 null 文本读回应一致");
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
            assertEquals(value, result, "Integer 边界值读回应一致");
            assertTrue(result instanceof Integer, "读回值运行时类型应为 Integer");
        }
    }

    // ==================== 4.5 null 实例与 null 值（EB-035 ~ EB-040） ====================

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
        assertThrows(NullPointerException.class, () -> invoker.getInt(intFieldIndex, null));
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
     * EB-039：向基本类型字段以通用入口写入 null 值，拆箱失败抛 NullPointerException。
     */
    @Test
    void eb039_writeNullToPrimitiveFieldThrows() {
        assertThrows(NullPointerException.class, () -> invoker.set(intFieldIndex, entity, null));
    }

    /**
     * EB-040：向引用字段写入 null 值，读回 null，不抛异常。
     * <p>
     * 与 FT-034 的边界侧断言：不重复 FT 的「再写新值」步骤。
     */
    @Test
    void eb040_writeNullToReferenceFieldIsAllowed() {
        invoker.set(stringFieldIndex, entity, null);
        assertNull(invoker.get(stringFieldIndex, entity), "引用字段写 null 后应读回 null");
    }

    // ==================== 4.6 极端访问序列（EB-041 ~ EB-047） ====================

    /**
     * EB-041：高强度连续读写 1000 次，每次读回值与当次写入值一致。
     */
    @Test
    void eb041_highIntensityLoop1000() {
        for (int i = 0; i < 1000; i++) {
            invoker.setInt(intFieldIndex, entity, i);
            assertEquals(i, invoker.getInt(intFieldIndex, entity), "第 " + i + " 次读回应一致");
        }
    }

    /**
     * EB-042：超高强度连续读写 10000 次，每次读回值与当次写入值一致。
     */
    @Test
    void eb042_highIntensityLoop10000() {
        for (int i = 0; i < 10000; i++) {
            invoker.setInt(intFieldIndex, entity, i);
            assertEquals(i, invoker.getInt(intFieldIndex, entity), "第 " + i + " 次读回应一致");
        }
    }

    /**
     * EB-043：重复写入相同值 100 次，每次读回值一致。
     */
    @Test
    void eb043_repeatedSameValue() {
        for (int i = 0; i < 100; i++) {
            invoker.setInt(intFieldIndex, entity, 42);
            assertEquals(42, invoker.getInt(intFieldIndex, entity), "重复写入后读回应一致");
        }
    }

    /**
     * EB-044：索引两端反复切换访问。
     * <p>
     * 交替访问索引 0（booleanField）与索引 9（stringField）各 100 次，
     * 两字段读回值与各自写入值一致，互不干扰（与 FT-032 的全字段升序批量读写为不同访问模式）。
     */
    @Test
    void eb044_bothEndsIndicesSwitchingAccess() {
        for (int i = 0; i < 100; i++) {
            // 三级排序后 booleanField（描述符 Z）位于索引 9
            invoker.setBoolean(booleanFieldIndex, entity, i % 2 == 0);
            // stringField（描述符 L）位于索引 7
            invoker.set(stringFieldIndex, entity, "value-" + i);

            assertEquals(i % 2 == 0, invoker.getBoolean(booleanFieldIndex, entity), "booleanField 读回应一致");
            assertEquals("value-" + i, invoker.get(stringFieldIndex, entity), "stringField 读回应一致");
        }
    }

    /**
     * EB-045：全字段逆序访问。
     * <p>
     * 按索引降序（9..0）写入后按同一顺序读取，每字段读回值正确。
     */
    @Test
    void eb045_allFieldsReverse() {
        // 按索引降序写入（9..0）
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

        // 按同一顺序读取，逐字段比对
        assertEquals("str", invoker.get(stringFieldIndex, entity), "stringField 读回应正确");
        assertEquals(999, invoker.get(integerFieldIndex, entity), "integerField 读回应正确");
        assertEquals((short) 2, invoker.getShort(shortFieldIndex, entity), "shortField 读回应正确");
        assertEquals(4L, invoker.getLong(longFieldIndex, entity), "longField 读回应正确");
        assertEquals(3, invoker.getInt(intFieldIndex, entity), "intField 读回应正确");
        assertEquals(5.0f, invoker.getFloat(floatFieldIndex, entity), 0.0001f, "floatField 读回应正确");
        assertEquals(6.0, invoker.getDouble(doubleFieldIndex, entity), 0.000001, "doubleField 读回应正确");
        assertEquals('C', invoker.getChar(charFieldIndex, entity), "charField 读回应正确");
        assertEquals((byte) 1, invoker.getByte(byteFieldIndex, entity), "byteField 读回应正确");
        assertTrue(invoker.getBoolean(booleanFieldIndex, entity), "booleanField 读回应正确");
    }

    /**
     * EB-046：多字段交替访问。
     * <p>
     * 交替访问 intField 与 stringField，两字段互不干扰，读回值正确。
     */
    @Test
    void eb046_alternatingFields() {
        invoker.setInt(intFieldIndex, entity, 1);
        invoker.set(stringFieldIndex, entity, "A");
        assertEquals(1, invoker.getInt(intFieldIndex, entity), "intField 读回值应正确");
        assertEquals("A", invoker.get(stringFieldIndex, entity), "stringField 读回值应正确");

        invoker.setInt(intFieldIndex, entity, 2);
        invoker.set(stringFieldIndex, entity, "B");
        assertEquals(2, invoker.getInt(intFieldIndex, entity), "intField 读回值应正确");
        assertEquals("B", invoker.get(stringFieldIndex, entity), "stringField 读回值应正确");
    }

    /**
     * EB-047：多实例相互独立。
     * <p>
     * 同一访问器对两个实例分别写入不同值，两实例读回各自的值，互不影响。
     */
    @Test
    void eb047_multipleInstancesAreIndependent() {
        AllTypesFieldTestEntity first = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity second = new AllTypesFieldTestEntity();

        invoker.setInt(intFieldIndex, first, 100);
        invoker.setInt(intFieldIndex, second, 200);

        assertEquals(100, invoker.getInt(intFieldIndex, first), "第一实例应读回自己的值");
        assertEquals(200, invoker.getInt(intFieldIndex, second), "第二实例应读回自己的值");
    }

    // ==================== 4.7 阈值与索引空间边界（EB-048 ~ EB-051、EB-054、EB-055） ====================

    /**
     * EB-048：字段数恰好等于阈值 450（夹具 J）。
     * <p>
     * 用例只断言对外行为：Holder 非空，首（field1）、中（field225）、末（field450）
     * 字段读写正确，索引集合恰为 {0..449}；实现路径选择不作为断言目标。
     */
    @Test
    void eb048_thresholdFieldCountReadWrite() {
        Holder<FieldAccessors> holder = FieldAccessors.of(ThresholdFieldsEntity.class);
        assertTrue(holder.nonEmpty(), "阈值类应返回非空 Holder");
        FieldAccessors factory = Objects.requireNonNull(holder.value(), "非空 Holder 应持有访问器");
        ThresholdFieldsEntity thresholdEntity = new ThresholdFieldsEntity();
        String[] probeNames = {"field1", "field225", "field450"};
        for (String name : probeNames) {
            int index = factory.getterIndexOfName(name);
            factory.set(index, thresholdEntity, 123);
            assertEquals(123, factory.get(index, thresholdEntity), "字段 " + name + " 读写应正确");
        }

        // 索引集合恰为 {0..449}，无重复、无跳号
        Set<Integer> indices = new HashSet<>();
        for (int i = 1; i <= 450; i++) {
            indices.add(factory.getterIndexOfName("field" + i));
        }
        Set<Integer> expected = new HashSet<>();
        for (int i = 0; i < 450; i++) {
            expected.add(i);
        }
        assertEquals(expected, indices, "索引集合应恰为 {0..449}");
    }

    /**
     * EB-049：同名但类型不同的字段（夹具 K）。
     * <p>
     * 父子同名字段各占一个索引：按名查询命中子类 int 字段，读取得 7；
     * 父类 String {@code dup} 按字段对象查询得到另一索引，读取得 {@code "parent-dup"}。
     */
    @Test
    void eb049_sameNameDifferentTypeFieldKeepsChildDeclaration() throws Exception {
        SameNameDiffTypeChildEntity child = new SameNameDiffTypeChildEntity();

        // 直接观察字段收集结果：父子 dup 各占一项，子类声明在前
        List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(SameNameDiffTypeChildEntity.class);
        assertEquals(2, fields.size(), "父子同名 dup 应各占一项");
        assertEquals("dup", fields.get(0).field().getName());
        assertEquals(int.class, fields.get(0).field().getType(), "子类 int 字段应在前");
        assertEquals("dup", fields.get(1).field().getName());
        assertEquals(String.class, fields.get(1).field().getType(), "父类 String 字段应在后");

        // 按名查询命中子类 int 字段，值为 7
        FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(SameNameDiffTypeChildEntity.class)).value();
        int dupIndex = factory.getterIndexOfName("dup");
        assertTrue(dupIndex >= 0, "dup 应有有效索引");
        assertEquals(7, factory.getInt(dupIndex, child), "应读得子类 int 字段值 7");

        // 按父类字段对象查询得到另一有效索引，读取得父类字段值
        Field parentField = SameNameDiffTypeParentEntity.class.getDeclaredField("dup");
        int parentIndex = factory.getterIndexOfField(parentField);
        assertTrue(parentIndex >= 0, "父类字段对象应有有效索引");
        assertNotEquals(dupIndex, parentIndex, "父子同名字段索引应不同");
        assertEquals("parent-dup", factory.get(parentIndex, child));
    }

    /**
     * EB-050：字段名为 null 抛 NullPointerException；空串查询返回 -1。
     */
    @Test
    void eb050_nullAndEmptyFieldNameQueries() {
        FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();

        assertThrows(NullPointerException.class, () -> factory.getterIndexOfName(null),
                "null 字段名查询应抛 NullPointerException");
        assertEquals(-1, factory.getterIndexOfName(""), "空串字段名查询应返回 -1");
    }

    /**
     * EB-051：无字段类的聚合层返回空 Holder，零字段基础访问器拦截任意索引（夹具 H）。
     * <p>
     * 字节码生成对零字段类不产生访问器，故以 VarHandle 基础访问器验证「字段数为 0、索引 0 越界」
     * 这一对外行为；聚合层空结果按 Holder#isEmpty() 判定。
     */
    @Test
    void eb051_emptyEntityAggregateAndBaseBehavior() {
        assertTrue(FieldAccessors.of(EmptyFieldEntity.class).isEmpty(), "无可访问字段时 Holder 应为空");
        FieldVarHandleInvoker emptyInvoker = FieldVarHandleInvoker.of(EmptyFieldEntity.class);
        assertInvalidFieldIndex(() -> emptyInvoker.get(0, new EmptyFieldEntity()), 0);
    }

    /**
     * EB-054：聚合层非法统一索引在读写入口先于读写被拦截（夹具 C）。
     * <p>
     * 统一索引 -1 与 9（等于字段总数）均抛 IllegalArgumentException 且消息带出索引；
     * 拦截发生在字段写入前，实例状态不变。
     */
    @Test
    void eb054_aggregateRejectsInvalidUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class).value(),
                "夹具 C 应存在可访问字段");
        ChildEntity child = new ChildEntity();

        assertInvalidFieldIndex(() -> accessors.get(-1, child), -1);
        assertInvalidFieldIndex(() -> accessors.setInt(9, child, 11), 9);

        assertEquals("child-public", child.publicField, "拦截后子类字段不应变化");
        assertEquals(10, accessors.getInt(accessors.getterIndexOfName("protectedField"), child),
                "拦截后父类字段不应变化");
    }

    /**
     * EB-055：synthetic 字段排除后索引空间连续无空洞（夹具 G）。
     * <p>
     * InnerEntity 反射可见字段含 synthetic final this$0 与普通 int x；
     * 解析结果只应保留 x（索引 0），以索引 1 读取应在路由前抛 IllegalArgumentException。
     */
    @Test
    void eb055_syntheticExcludedKeepsIndexSpaceContiguous() {
        List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(OuterEntity.InnerEntity.class);
        assertEquals(1, fields.size(), "synthetic 字段排除后应只剩普通字段 x");
        assertEquals("x", fields.get(0).field().getName(), "唯一字段应为 x");
        assertFalse(fields.get(0).field().isSynthetic(), "保留字段不应是 synthetic");

        FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(OuterEntity.InnerEntity.class)).value();
        assertNotNull(factory, "InnerEntity 应存在可访问字段");
        assertEquals(0, factory.getterIndexOfName("x"), "x 应为唯一索引 0");

        OuterEntity.InnerEntity inner = new OuterEntity().new InnerEntity();
        assertThrows(IllegalArgumentException.class, () -> factory.get(1, inner),
                "synthetic 不占索引位，索引 1 应越界");
    }
}
