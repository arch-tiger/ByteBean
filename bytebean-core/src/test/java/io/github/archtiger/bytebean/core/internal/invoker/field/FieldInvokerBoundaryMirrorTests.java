package io.github.archtiger.bytebean.core.internal.invoker.field;

import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.EmptyFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.FinalFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.OuterEntity;
import io.github.archtiger.bytebean.core.fixtures.field.SameNameDiffTypeChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.SameNameDiffTypeParentEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ThresholdFieldsEntity;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.Holder;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 字段基础 invoker 两条实现路径共用的极端边界用例（EB-001 ~ EB-057）。
 * <p>
 * 编号与预期来自 {@code docs/core/测试用例/FieldInvoker测试用例.md}；镜像文件只创建具体 invoker。
 */
abstract class FieldInvokerBoundaryMirrorTests {

    /** 夹具 A 实例字段总数。 */
    private static final int FIELD_COUNT = 10;

    /** 当前夹具 A 实例。 */
    private AllTypesFieldTestEntity entity;

    /** 当前镜像路径的基础 invoker。 */
    private RawFieldInvoker invoker;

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

    /** 由镜像文件提供基础 invoker 创建方式。 */
    protected abstract RawFieldInvoker createInvoker(Class<?> targetClass);

    /** 每个用例前重建夹具、访问器与局部索引。 */
    @BeforeEach
    void setUp() {
        entity = new AllTypesFieldTestEntity();
        invoker = Objects.requireNonNull(createInvoker(AllTypesFieldTestEntity.class));
        booleanFieldIndex = localIndexOf("booleanField");
        byteFieldIndex = localIndexOf("byteField");
        charFieldIndex = localIndexOf("charField");
        doubleFieldIndex = localIndexOf("doubleField");
        floatFieldIndex = localIndexOf("floatField");
        intFieldIndex = localIndexOf("intField");
        integerFieldIndex = localIndexOf("integerField");
        longFieldIndex = localIndexOf("longField");
        shortFieldIndex = localIndexOf("shortField");
        stringFieldIndex = localIndexOf("stringField");
    }

    /**
     * EB-001：索引 -1 时全部读写入口抛 IllegalArgumentException。
     */
    @Test
    void eb001NegativeOneIndexIsRejectedByAllAccessors() {
        for (Executable operation : invalidIndexOperations(-1)) {
            assertThrows(IllegalArgumentException.class, operation);
        }
    }

    /**
     * EB-002：索引等于字段总数时读写入口抛 IllegalArgumentException。
     */
    @Test
    void eb002IndexEqualToFieldCountIsRejected() {
        for (Executable operation : invalidIndexOperations(FIELD_COUNT)) {
            assertThrows(IllegalArgumentException.class, operation);
        }
    }

    /**
     * EB-003：Integer.MIN_VALUE 索引被拒绝。
     */
    @Test
    void eb003MinIntegerIndexIsRejected() {
        assertInvalidFieldIndex(() -> invoker.get(Integer.MIN_VALUE, entity), Integer.MIN_VALUE);
    }

    /**
     * EB-004：Integer.MAX_VALUE 索引被拒绝。
     */
    @Test
    void eb004MaxIntegerIndexIsRejected() {
        assertInvalidFieldIndex(() -> invoker.get(Integer.MAX_VALUE, entity), Integer.MAX_VALUE);
    }

    /**
     * EB-005：越界异常类型不是 IndexOutOfBoundsException。
     */
    @Test
    void eb005OutOfBoundsIsNotIndexOutOfBoundsException() {
        Throwable exception = assertThrows(IllegalArgumentException.class,
                () -> invoker.get(FIELD_COUNT, entity));
        assertFalse(exception instanceof IndexOutOfBoundsException);
    }

    /**
     * EB-006：越界消息使用约定格式并带出索引值。
     */
    @Test
    void eb006OutOfBoundsMessageContainsIndex() {
        assertInvalidFieldIndex(() -> invoker.get(FIELD_COUNT, entity), FIELD_COUNT);
    }

    /**
     * EB-007：getInt 访问 byte 字段抛 IllegalArgumentException。
     */
    @Test
    void eb007GetIntOnByteFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getInt(byteFieldIndex, entity), byteFieldIndex);
    }

    /**
     * EB-008：getByte 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb008GetByteOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getByte(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-009：getShort 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb009GetShortOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getShort(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-010：getLong 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb010GetLongOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getLong(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-011：getFloat 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb011GetFloatOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getFloat(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-012：getDouble 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb012GetDoubleOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getDouble(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-013：getBoolean 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb013GetBooleanOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getBoolean(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-014：getChar 访问 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb014GetCharOnIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getChar(intFieldIndex, entity), intFieldIndex);
    }

    /**
     * EB-015：任一基础类型 getter 访问引用字段抛 IllegalArgumentException。
     */
    @Test
    void eb015PrimitiveGetterOnReferenceFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.getInt(stringFieldIndex, entity), stringFieldIndex);
        assertInvalidFieldIndex(() -> invoker.getBoolean(stringFieldIndex, entity), stringFieldIndex);
        assertInvalidFieldIndex(() -> invoker.getDouble(stringFieldIndex, entity), stringFieldIndex);
    }

    /**
     * EB-016：setInt 访问非 int 字段抛 IllegalArgumentException。
     */
    @Test
    void eb016SetIntOnNonIntFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.setInt(byteFieldIndex, entity, 1), byteFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setInt(stringFieldIndex, entity, 1), stringFieldIndex);
    }

    /**
     * EB-017：setByte 访问非 byte 字段抛 IllegalArgumentException。
     */
    @Test
    void eb017SetByteOnNonByteFieldThrows() {
        assertInvalidFieldIndex(() -> invoker.setByte(intFieldIndex, entity, (byte) 1), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setByte(stringFieldIndex, entity, (byte) 1), stringFieldIndex);
    }

    /**
     * EB-018：其余基础类型 setter 访问 int 字段均抛 IllegalArgumentException。
     */
    @Test
    void eb018OtherPrimitiveSettersOnWrongTypeThrow() {
        assertInvalidFieldIndex(() -> invoker.setShort(intFieldIndex, entity, (short) 1), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setLong(intFieldIndex, entity, 1L), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setFloat(intFieldIndex, entity, 1.0f), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setDouble(intFieldIndex, entity, 1.0), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setBoolean(intFieldIndex, entity, true), intFieldIndex);
        assertInvalidFieldIndex(() -> invoker.setChar(intFieldIndex, entity, 'A'), intFieldIndex);
    }

    /**
     * EB-056：写入不可写字段且类型不符时，统一报 Invalid field index。
     */
    @Test
    void eb056NotWritableReportsInvalidFieldIndex() {
        RawFieldInvoker finalInvoker = Objects.requireNonNull(createInvoker(FinalFieldEntity.class));
        int index = localIndexOf(FinalFieldEntity.class, "finalField");
        FinalFieldEntity finalEntity = new FinalFieldEntity();
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> finalInvoker.setLong(index, finalEntity, 1L));
        assertEquals("Invalid field index: " + index, exception.getMessage());
        assertEquals(100, finalInvoker.getInt(index, finalEntity));
    }

    /**
     * EB-052：通用入口向基本类型字段写入不兼容值抛 ClassCastException。
     */
    @Test
    void eb052IncompatibleValueOnPrimitiveFieldThrows() {
        assertThrows(ClassCastException.class, () -> invoker.set(intFieldIndex, entity, "not-an-Integer"));
        assertEquals(0, entity.getIntField());
    }

    /**
     * EB-053：通用入口向引用字段写入不兼容值抛 ClassCastException。
     */
    @Test
    void eb053IncompatibleValueOnReferenceFieldThrows() {
        assertThrows(ClassCastException.class, () -> invoker.set(stringFieldIndex, entity, 123));
        assertNull(entity.getStringField());
    }

    /**
     * EB-019：byte 边界值往返一致。
     */
    @Test
    void eb019ByteBoundaries() {
        for (byte value : new byte[]{Byte.MIN_VALUE, Byte.MAX_VALUE, 0, -1}) {
            invoker.setByte(byteFieldIndex, entity, value);
            assertEquals(value, invoker.getByte(byteFieldIndex, entity));
        }
    }

    /**
     * EB-020：short 边界值往返一致。
     */
    @Test
    void eb020ShortBoundaries() {
        for (short value : new short[]{Short.MIN_VALUE, Short.MAX_VALUE, 0, -1}) {
            invoker.setShort(shortFieldIndex, entity, value);
            assertEquals(value, invoker.getShort(shortFieldIndex, entity));
        }
    }

    /**
     * EB-021：int 边界值往返一致。
     */
    @Test
    void eb021IntBoundaries() {
        for (int value : new int[]{Integer.MIN_VALUE, Integer.MAX_VALUE, 0, -1}) {
            invoker.setInt(intFieldIndex, entity, value);
            assertEquals(value, invoker.getInt(intFieldIndex, entity));
        }
    }

    /**
     * EB-022：long 边界值往返一致。
     */
    @Test
    void eb022LongBoundaries() {
        for (long value : new long[]{Long.MIN_VALUE, Long.MAX_VALUE, 0L, -1L}) {
            invoker.setLong(longFieldIndex, entity, value);
            assertEquals(value, invoker.getLong(longFieldIndex, entity));
        }
    }

    /**
     * EB-023：float 最小正数与最大有限值往返一致。
     */
    @Test
    void eb023FloatExtremes() {
        invoker.setFloat(floatFieldIndex, entity, Float.MIN_VALUE);
        assertEquals(Float.MIN_VALUE, invoker.getFloat(floatFieldIndex, entity));
        invoker.setFloat(floatFieldIndex, entity, Float.MAX_VALUE);
        assertEquals(Float.MAX_VALUE, invoker.getFloat(floatFieldIndex, entity));
    }

    /**
     * EB-024：float 正负无穷按判定方法验证符号。
     */
    @Test
    void eb024FloatInfinity() {
        invoker.setFloat(floatFieldIndex, entity, Float.POSITIVE_INFINITY);
        assertTrue(Float.isInfinite(invoker.getFloat(floatFieldIndex, entity)));
        assertTrue(invoker.getFloat(floatFieldIndex, entity) > 0);

        invoker.setFloat(floatFieldIndex, entity, Float.NEGATIVE_INFINITY);
        assertTrue(Float.isInfinite(invoker.getFloat(floatFieldIndex, entity)));
        assertTrue(invoker.getFloat(floatFieldIndex, entity) < 0);
    }

    /**
     * EB-025：float NaN 往返后仍判为 NaN。
     */
    @Test
    void eb025FloatNaN() {
        invoker.setFloat(floatFieldIndex, entity, Float.NaN);
        assertTrue(Float.isNaN(invoker.getFloat(floatFieldIndex, entity)));
    }

    /**
     * EB-026：float 零值与最小规格化数按 Float.compare 语义往返。
     */
    @Test
    void eb026FloatZeroAndMinNormal() {
        invoker.setFloat(floatFieldIndex, entity, 0.0f);
        assertEquals(0.0f, invoker.getFloat(floatFieldIndex, entity));
        invoker.setFloat(floatFieldIndex, entity, -0.0f);
        assertEquals(-0.0f, invoker.getFloat(floatFieldIndex, entity));
        invoker.setFloat(floatFieldIndex, entity, Float.MIN_NORMAL);
        assertEquals(Float.MIN_NORMAL, invoker.getFloat(floatFieldIndex, entity));
    }

    /**
     * EB-027：double 极值、无穷、NaN、零值与最小规格化数往返一致。
     */
    @Test
    void eb027DoubleSpecialValues() {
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
     * EB-028：char 最小值、最大值与空字符往返一致。
     */
    @Test
    void eb028CharBoundaries() {
        for (char value : new char[]{Character.MIN_VALUE, Character.MAX_VALUE, '\u0000'}) {
            invoker.setChar(charFieldIndex, entity, value);
            assertEquals(value, invoker.getChar(charFieldIndex, entity));
        }
    }

    /**
     * EB-029：Unicode 字符往返一致。
     */
    @Test
    void eb029CharUnicode() {
        for (char value : new char[]{'中', '\uFFFF', '\u1234'}) {
            invoker.setChar(charFieldIndex, entity, value);
            assertEquals(value, invoker.getChar(charFieldIndex, entity));
        }
    }

    /**
     * EB-030：boolean 两态往返一致。
     */
    @Test
    void eb030BooleanBothStates() {
        invoker.setBoolean(booleanFieldIndex, entity, true);
        assertTrue(invoker.getBoolean(booleanFieldIndex, entity));
        invoker.setBoolean(booleanFieldIndex, entity, false);
        assertFalse(invoker.getBoolean(booleanFieldIndex, entity));
    }

    /**
     * EB-031：空串与单空格往返一致。
     */
    @Test
    void eb031StringEmptyAndBlank() {
        invoker.set(stringFieldIndex, entity, "");
        assertEquals("", invoker.get(stringFieldIndex, entity));
        invoker.set(stringFieldIndex, entity, " ");
        assertEquals(" ", invoker.get(stringFieldIndex, entity));
    }

    /**
     * EB-032：换行、制表、反斜杠与双引号原样往返。
     */
    @Test
    void eb032StringSpecialCharacters() {
        for (String value : new String[]{"\n", "\t", "\\", "\""}) {
            invoker.set(stringFieldIndex, entity, value);
            assertEquals(value, invoker.get(stringFieldIndex, entity));
        }
    }

    /**
     * EB-033：中文与字面文本 "null" 原样往返，与 null 区分。
     */
    @Test
    void eb033StringChineseAndLiteralNull() {
        invoker.set(stringFieldIndex, entity, "中文");
        assertEquals("中文", invoker.get(stringFieldIndex, entity));
        invoker.set(stringFieldIndex, entity, "null");
        assertEquals("null", invoker.get(stringFieldIndex, entity));
    }

    /**
     * EB-034：Integer 装箱边界往返一致且类型为 Integer。
     */
    @Test
    void eb034IntegerBoxingBoundaries() {
        for (Integer value : new Integer[]{Integer.MIN_VALUE, Integer.MAX_VALUE, 0, -1}) {
            invoker.set(integerFieldIndex, entity, value);
            Object result = invoker.get(integerFieldIndex, entity);
            assertEquals(value, result);
            assertEquals(Integer.class, result.getClass());
        }
    }

    /**
     * EB-035：通用读取时实例为 null 抛 NullPointerException。
     */
    @Test
    void eb035GenericGetWithNullInstanceThrows() {
        assertThrows(NullPointerException.class, () -> invoker.get(stringFieldIndex, null));
    }

    /**
     * EB-036：特化读取时实例为 null 抛 NullPointerException。
     */
    @Test
    void eb036SpecializedGetWithNullInstanceThrows() {
        assertThrows(NullPointerException.class, () -> invoker.getInt(intFieldIndex, null));
    }

    /**
     * EB-037：通用写入时实例为 null 抛 NullPointerException。
     */
    @Test
    void eb037GenericSetWithNullInstanceThrows() {
        assertThrows(NullPointerException.class, () -> invoker.set(stringFieldIndex, null, "value"));
    }

    /**
     * EB-038：特化写入时实例为 null 抛 NullPointerException。
     */
    @Test
    void eb038SpecializedSetWithNullInstanceThrows() {
        assertThrows(NullPointerException.class, () -> invoker.setInt(intFieldIndex, null, 1));
    }

    /**
     * EB-039：向基本类型字段写 null 抛 NullPointerException。
     */
    @Test
    void eb039NullValueOnPrimitiveFieldThrows() {
        assertThrows(NullPointerException.class, () -> invoker.set(intFieldIndex, entity, null));
    }

    /**
     * EB-040：向引用字段写 null 后被接受并读回 null。
     */
    @Test
    void eb040NullValueOnReferenceFieldIsAllowed() {
        invoker.set(stringFieldIndex, entity, null);
        assertNull(invoker.get(stringFieldIndex, entity));
    }

    /**
     * EB-041：同一 int 字段连续读写 1000 次状态一致。
     */
    @Test
    void eb041ThousandReadWriteRounds() {
        for (int value = 0; value < 1000; value++) {
            invoker.setInt(intFieldIndex, entity, value);
            assertEquals(value, invoker.getInt(intFieldIndex, entity));
        }
    }

    /**
     * EB-042：同一 int 字段连续读写 10000 次状态一致。
     */
    @Test
    void eb042TenThousandReadWriteRounds() {
        for (int value = 0; value < 10000; value++) {
            invoker.setInt(intFieldIndex, entity, value);
            assertEquals(value, invoker.getInt(intFieldIndex, entity));
        }
    }

    /**
     * EB-043：重复写同一值 100 次读回一致。
     */
    @Test
    void eb043RepeatedSameValue() {
        for (int round = 0; round < 100; round++) {
            invoker.setInt(intFieldIndex, entity, 42);
            assertEquals(42, invoker.getInt(intFieldIndex, entity));
        }
    }

    /**
     * EB-044：boolean 与 String 字段交替各访问 100 次互不干扰。
     */
    @Test
    void eb044AlternatingBooleanAndStringFields() {
        for (int round = 0; round < 100; round++) {
            invoker.setBoolean(booleanFieldIndex, entity, round % 2 == 0);
            invoker.set(stringFieldIndex, entity, "value-" + round);
            assertEquals(round % 2 == 0, invoker.getBoolean(booleanFieldIndex, entity));
            assertEquals("value-" + round, invoker.get(stringFieldIndex, entity));
        }
    }

    /**
     * EB-045：按索引降序写入后按同序读取。
     */
    @Test
    void eb045DescendingIndexOrder() {
        Object[] values = {(byte) 1, (short) 2, 3, 4L, 5.5f, 6.5d, true, 'Z', "desc", 7};
        int[] indexes = {byteFieldIndex, shortFieldIndex, intFieldIndex, longFieldIndex,
                floatFieldIndex, doubleFieldIndex, booleanFieldIndex, charFieldIndex,
                stringFieldIndex, integerFieldIndex};
        for (int round = indexes.length - 1; round >= 0; round--) {
            invoker.set(indexes[round], entity, values[round]);
        }
        for (int round = indexes.length - 1; round >= 0; round--) {
            assertEquals(values[round], invoker.get(indexes[round], entity));
        }
    }

    /**
     * EB-046：int 与 String 字段短序列交替访问互不干扰。
     */
    @Test
    void eb046AlternatingIntAndStringFields() {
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
     * EB-047：同一访问器操作两个实例，状态互不影响。
     */
    @Test
    void eb047InstancesAreIndependent() {
        AllTypesFieldTestEntity first = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity second = new AllTypesFieldTestEntity();
        invoker.setInt(intFieldIndex, first, 100);
        invoker.setInt(intFieldIndex, second, 200);
        assertEquals(100, invoker.getInt(intFieldIndex, first));
        assertEquals(200, invoker.getInt(intFieldIndex, second));
    }

    /**
     * EB-048：规模边界夹具首 / 中 / 末字段可读写且索引连续。
     */
    @Test
    void eb048ThresholdFieldCountReadWrite() {
        Holder<FieldAccessors> holder = FieldAccessors.of(ThresholdFieldsEntity.class);
        assertTrue(holder.nonEmpty());
        FieldAccessors accessors = Objects.requireNonNull(holder.value());
        ThresholdFieldsEntity thresholdEntity = new ThresholdFieldsEntity();
        for (String name : new String[]{"field1", "field225", "field450"}) {
            int index = accessors.getterIndexOfName(name);
            assertTrue(index >= 0);
            accessors.set(index, thresholdEntity, 123);
            assertEquals(123, accessors.get(index, thresholdEntity));
        }
        Set<Integer> indexes = new HashSet<>();
        for (int fieldNumber = 1; fieldNumber <= 450; fieldNumber++) {
            indexes.add(accessors.getterIndexOfName("field" + fieldNumber));
        }
        Set<Integer> expected = new HashSet<>();
        for (int index = 0; index < 450; index++) {
            expected.add(index);
        }
        assertEquals(expected, indexes);
    }

    /**
     * EB-049：同名异类型字段按名命中子类，按父类字段对象命中父类。
     */
    @Test
    void eb049SameNameDifferentTypeFields() throws Exception {
        List<FieldAccessMeta> fields =
                ByteBeanMemberResolver.resolveFields(SameNameDiffTypeChildEntity.class);
        assertEquals(2, fields.size());
        assertEquals(int.class, fields.get(0).field().getType());
        assertEquals(String.class, fields.get(1).field().getType());

        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(SameNameDiffTypeChildEntity.class).value());
        SameNameDiffTypeChildEntity child = new SameNameDiffTypeChildEntity();
        int childIndex = accessors.getterIndexOfName("dup");
        assertTrue(childIndex >= 0);
        assertEquals(7, accessors.getInt(childIndex, child));

        Field parentField = SameNameDiffTypeParentEntity.class.getDeclaredField("dup");
        int parentIndex = accessors.getterIndexOfField(parentField);
        assertTrue(parentIndex >= 0);
        assertNotEquals(childIndex, parentIndex);
        assertEquals("parent-dup", accessors.get(parentIndex, child));
    }

    /**
     * EB-050：字段名 null 抛 NullPointerException，空串返回 -1。
     */
    @Test
    void eb050NullAndEmptyFieldName() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.getterIndexOfName(null));
        assertEquals(-1, accessors.getterIndexOfName(""));
    }

    /**
     * EB-051：无可访问字段类返回空 Holder，零字段基础访问器索引 0 越界。
     */
    @Test
    void eb051EmptyClassAggregateAndBaseBehavior() {
        assertTrue(FieldAccessors.of(EmptyFieldEntity.class).isEmpty());
        RawFieldInvoker emptyInvoker = FieldVarHandleInvoker.of(EmptyFieldEntity.class);
        assertNotNull(emptyInvoker);
        assertInvalidFieldIndex(() -> emptyInvoker.get(0, new EmptyFieldEntity()), 0);
    }

    /**
     * EB-054：聚合层非法统一索引被拦截且实例状态不变。
     */
    @Test
    void eb054AggregateRejectsInvalidUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class).value());
        ChildEntity child = new ChildEntity();
        assertInvalidFieldIndex(() -> accessors.get(-1, child), -1);
        assertInvalidFieldIndex(() -> accessors.setInt(9, child, 11), 9);
        assertEquals("child-public", child.publicField);
        assertEquals(10, accessors.getInt(accessors.getterIndexOfName("protectedField"), child));
    }

    /**
     * EB-055：synthetic 字段占索引位且因 final 只读，越界索引按约定拦截。
     */
    @Test
    void eb055SyntheticFieldKeepsIndexSpaceContiguous() {
        List<FieldAccessMeta> fields =
                ByteBeanMemberResolver.resolveFields(OuterEntity.InnerEntity.class);
        assertEquals(2, fields.size());
        assertEquals(2, fields.stream().map(access -> access.field().getName()).distinct().count());
        assertTrue(fields.stream().anyMatch(access -> access.field().getName().equals("this$0")));
        assertTrue(fields.stream().anyMatch(access -> access.field().getName().equals("x")));
        assertTrue(fields.stream()
                .filter(access -> access.field().getName().equals("this$0"))
                .allMatch(access -> !access.writable()));

        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(OuterEntity.InnerEntity.class).value());
        assertEquals(-1, accessors.setterIndexOfName("this$0"));
        OuterEntity outer = new OuterEntity();
        OuterEntity.InnerEntity inner = outer.new InnerEntity();
        assertInvalidFieldIndex(() -> accessors.get(2, inner), 2);
    }

    /** EB-057：单声明字段的直接读写路径拒绝其他索引，失败写入不改变字段值。 */
    @Test
    void eb057SingleFieldDispatchRejectsOtherIndices() {
        RawFieldInvoker singleFieldInvoker = Objects.requireNonNull(createInvoker(SameNameDiffTypeChildEntity.class));
        SameNameDiffTypeChildEntity singleFieldEntity = new SameNameDiffTypeChildEntity();
        int validIndex = localIndexOf(SameNameDiffTypeChildEntity.class, "dup");
        int invalidIndex = validIndex + 1;

        assertEquals(7, singleFieldInvoker.get(validIndex, singleFieldEntity));
        assertInvalidFieldIndex(() -> singleFieldInvoker.get(invalidIndex, singleFieldEntity), invalidIndex);
        assertInvalidFieldIndex(() -> singleFieldInvoker.set(invalidIndex, singleFieldEntity, 99), invalidIndex);
        assertEquals(7, singleFieldEntity.dup);

        singleFieldInvoker.set(validIndex, singleFieldEntity, 11);
        assertEquals(11, singleFieldInvoker.get(validIndex, singleFieldEntity));
    }

    /** 当前夹具 A 中按声明类过滤后的字段局部索引。 */
    private int localIndexOf(String fieldName) {
        return localIndexOf(AllTypesFieldTestEntity.class, fieldName);
    }

    /** 指定声明类中按声明类过滤后的字段局部索引。 */
    private static int localIndexOf(Class<?> declaringClass, String fieldName) {
        List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(declaringClass).stream()
                .filter(meta -> meta.field().getDeclaringClass() == declaringClass)
                .toList();
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index).field().getName().equals(fieldName)) {
                return index;
            }
        }
        throw new AssertionError(fieldName + " 不在 " + declaringClass.getName() + " 的局部索引空间");
    }

    /** 非法索引下应被拒绝的全部读写入口。 */
    private List<Executable> invalidIndexOperations(int index) {
        return List.of(
                () -> invoker.get(index, entity),
                () -> invoker.set(index, entity, 1),
                () -> invoker.getByte(index, entity),
                () -> invoker.getShort(index, entity),
                () -> invoker.getInt(index, entity),
                () -> invoker.getLong(index, entity),
                () -> invoker.getFloat(index, entity),
                () -> invoker.getDouble(index, entity),
                () -> invoker.getBoolean(index, entity),
                () -> invoker.getChar(index, entity),
                () -> invoker.setByte(index, entity, (byte) 1),
                () -> invoker.setShort(index, entity, (short) 1),
                () -> invoker.setInt(index, entity, 1),
                () -> invoker.setLong(index, entity, 1L),
                () -> invoker.setFloat(index, entity, 1.0f),
                () -> invoker.setDouble(index, entity, 1.0),
                () -> invoker.setBoolean(index, entity, true),
                () -> invoker.setChar(index, entity, 'A')
        );
    }

    /** 断言索引类异常的消息格式。 */
    private static void assertInvalidFieldIndex(Executable operation, int index) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, operation);
        assertEquals("Invalid field index: " + index, exception.getMessage());
    }
}
