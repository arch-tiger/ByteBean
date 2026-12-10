package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.EmptyFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.FinalFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.LargeFieldsEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ModifierFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ParentEntity;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import io.github.archtiger.bytebean.core.support.model.Holder;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FieldAccessors} 完整功能测试（FT-001 ~ FT-019）。
 * <p>
 * 用例依据 {@code docs/core/测试用例/FieldAccessors测试用例.md}，逐条验证聚合层的
 * 工厂、缓存、索引查询、统一索引读写与规模等价性。边界用例见 {@link FieldAccessorsBoundaryTest}。
 */
class FieldAccessorsTest {

    /**
     * FT-001：of() 对含可访问字段的类返回非空 Holder。
     */
    @Test
    void ft001_ofReturnsNonEmptyHolderForEntityWithFields() {
        Holder<FieldAccessors> holder = FieldAccessors.of(AllTypesFieldTestEntity.class);
        assertFalse(holder.isEmpty(), "含可访问字段的类应返回非空 Holder");
        assertNotNull(holder.value());
    }

    /**
     * FT-002：of() 对无可访问字段类返回空 Holder。
     */
    @Test
    void ft002_ofReturnsEmptyHolderForEntityWithoutFields() {
        assertTrue(FieldAccessors.of(EmptyFieldEntity.class).isEmpty(),
                "无可访问实例字段时应返回空 Holder");
    }

    /**
     * FT-003：of() 按目标类缓存，多次取得后索引与读写语义一致。
     */
    @Test
    void ft003_ofCachesByTargetClass() {
        Holder<FieldAccessors> first = FieldAccessors.of(AllTypesFieldTestEntity.class);
        Holder<FieldAccessors> second = FieldAccessors.of(AllTypesFieldTestEntity.class);
        assertFalse(first.isEmpty());
        assertFalse(second.isEmpty());

        FieldAccessors firstAccessors = Objects.requireNonNull(first.value());
        FieldAccessors secondAccessors = Objects.requireNonNull(second.value());
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        int index = firstAccessors.getFieldGetterIndexByName("intField");
        assertEquals(index, secondAccessors.getFieldGetterIndexByName("intField"));
        secondAccessors.setInt(index, entity, 42);
        assertEquals(42, firstAccessors.getInt(index, entity));
    }

    /**
     * FT-004：字段数不超过阈值的类可正常读写。
     */
    @Test
    void ft004_fieldsBelowThresholdCanBeReadAndWritten() {
        Holder<FieldAccessors> holder = FieldAccessors.of(AllTypesFieldTestEntity.class);
        assertFalse(holder.isEmpty());

        FieldAccessors accessors = Objects.requireNonNull(holder.value());
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        int index = accessors.getFieldGetterIndexByName("intField");
        accessors.setInt(index, entity, 42);
        assertEquals(42, accessors.getInt(index, entity));
    }

    /**
     * FT-005：字段数超过阈值的类可正常读写。
     */
    @Test
    void ft005_fieldsAboveThresholdCanBeReadAndWritten() {
        Holder<FieldAccessors> holder = FieldAccessors.of(LargeFieldsEntity.class);
        assertFalse(holder.isEmpty());

        FieldAccessors accessors = Objects.requireNonNull(holder.value());
        LargeFieldsEntity entity = new LargeFieldsEntity();
        int index = accessors.getFieldGetterIndexByName("field1");
        accessors.set(index, entity, 999);
        assertEquals(999, accessors.get(index, entity));
    }

    /**
     * FT-006：getFieldGetterIndexByName 按字段名精确匹配并返回可用于读取的索引。
     */
    @Test
    void ft006_getFieldGetterIndexByNameMatchesExistingField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        int index = accessors.getFieldGetterIndexByName("intField");
        assertTrue(index >= 0, "存在的字段应返回有效索引");
        assertEquals(0, accessors.getInt(index, new AllTypesFieldTestEntity()));
    }

    /**
     * FT-007：getFieldGetterIndexByName 对不存在字段返回 -1。
     */
    @Test
    void ft007_getFieldGetterIndexByNameReturnsMinusOneForMissingField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        assertEquals(-1, accessors.getFieldGetterIndexByName("nonExistent"));
    }

    /**
     * FT-008：final 字段 getter 索引有效，setter 索引为 -1。
     */
    @Test
    void ft008_finalFieldHasGetterIndexButNoSetterIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(FinalFieldEntity.class).value());
        int getterIndex = accessors.getFieldGetterIndexByName("finalField");
        assertTrue(getterIndex >= 0, "final 字段应可读");
        assertEquals(-1, accessors.getFieldSetterIndexByName("finalField"), "final 字段不可写");
        assertEquals(100, accessors.getInt(getterIndex, new FinalFieldEntity()));
    }

    /**
     * FT-009：可写字段的 setter 索引有效，写入后可读回。
     */
    @Test
    void ft009_writableFieldSetterIndexCanWriteAndReadBack() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        int setterIndex = accessors.getFieldSetterIndexByName("intField");
        assertTrue(setterIndex >= 0, "可写字段应返回有效 setter 索引");

        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        accessors.setInt(setterIndex, entity, 777);
        assertEquals(777, accessors.getInt(accessors.getFieldGetterIndexByName("intField"), entity));
    }

    /**
     * FT-010：统一索引读取子类 private 字段。
     */
    @Test
    void ft010_readChildPrivateFieldViaUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class).value());
        int index = accessors.getFieldGetterIndexByName("childField");
        assertTrue(index >= 0, "子类 private 字段应进入索引");
        assertEquals("child", accessors.get(index, new ChildEntity()));
    }

    /**
     * FT-011：统一索引读取父类 public / protected / private 字段。
     */
    @Test
    void ft011_readParentFieldsViaUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class).value());
        ChildEntity entity = new ChildEntity();

        assertEquals("parent-public-only", accessors.get(accessors.getFieldGetterIndexByName("publicOnly"), entity));
        assertEquals(10, accessors.getInt(accessors.getFieldGetterIndexByName("protectedField"), entity));
        assertEquals("parent-private", accessors.get(accessors.getFieldGetterIndexByName("privateField"), entity));
    }

    /**
     * FT-012：统一索引写入引用类型字段后读回正确。
     */
    @Test
    void ft012_writeThenReadStringFieldViaUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        int setterIndex = accessors.getFieldSetterIndexByName("stringField");
        accessors.set(setterIndex, entity, "hello");
        assertEquals("hello", accessors.get(accessors.getFieldGetterIndexByName("stringField"), entity));
    }

    /**
     * FT-013：8 种基本类型与引用类型的特化入口经统一索引读写正确。
     */
    @Test
    void ft013_specializedApisReadAndWriteViaUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        int byteIndex = accessors.getFieldSetterIndexByName("byteField");
        accessors.setByte(byteIndex, entity, (byte) 127);
        assertEquals((byte) 127, accessors.getByte(accessors.getFieldGetterIndexByName("byteField"), entity));

        int shortIndex = accessors.getFieldSetterIndexByName("shortField");
        accessors.setShort(shortIndex, entity, (short) 32767);
        assertEquals((short) 32767, accessors.getShort(accessors.getFieldGetterIndexByName("shortField"), entity));

        int intIndex = accessors.getFieldSetterIndexByName("intField");
        accessors.setInt(intIndex, entity, 2147483647);
        assertEquals(2147483647, accessors.getInt(accessors.getFieldGetterIndexByName("intField"), entity));

        int longIndex = accessors.getFieldSetterIndexByName("longField");
        accessors.setLong(longIndex, entity, 9999999999L);
        assertEquals(9999999999L, accessors.getLong(accessors.getFieldGetterIndexByName("longField"), entity));

        int floatIndex = accessors.getFieldSetterIndexByName("floatField");
        accessors.setFloat(floatIndex, entity, 3.14f);
        assertEquals(3.14f, accessors.getFloat(accessors.getFieldGetterIndexByName("floatField"), entity), 0.0001f);

        int doubleIndex = accessors.getFieldSetterIndexByName("doubleField");
        accessors.setDouble(doubleIndex, entity, 2.718281828);
        assertEquals(2.718281828, accessors.getDouble(accessors.getFieldGetterIndexByName("doubleField"), entity), 0.000001);

        int booleanIndex = accessors.getFieldSetterIndexByName("booleanField");
        accessors.setBoolean(booleanIndex, entity, true);
        assertTrue(accessors.getBoolean(accessors.getFieldGetterIndexByName("booleanField"), entity));

        int charIndex = accessors.getFieldSetterIndexByName("charField");
        accessors.setChar(charIndex, entity, 'Z');
        assertEquals('Z', accessors.getChar(accessors.getFieldGetterIndexByName("charField"), entity));

        int objectIndex = accessors.getFieldSetterIndexByName("stringField");
        accessors.set(objectIndex, entity, "specialized-works");
        assertEquals("specialized-works", accessors.get(accessors.getFieldGetterIndexByName("stringField"), entity));
    }

    /**
     * FT-014：两条实现路径经聚合层读写同名字段，读回值一致。
     */
    @Test
    void ft014_bothPathsProduceEquivalentReadbackValues() {
        FieldByteCodeInvoker byteCodeInvoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        FieldVarHandleInvoker varHandleInvoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        assertNotNull(byteCodeInvoker);
        assertNotNull(varHandleInvoker);

        int intIndex = accessors.getFieldGetterIndexByName("intField");
        int stringIndex = accessors.getFieldGetterIndexByName("stringField");
        AllTypesFieldTestEntity byteCodeEntity = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity varHandleEntity = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity aggregateEntity = new AllTypesFieldTestEntity();

        byteCodeInvoker.setInt(intIndex, byteCodeEntity, 111);
        varHandleInvoker.setInt(intIndex, varHandleEntity, 111);
        accessors.setInt(intIndex, aggregateEntity, 111);
        byteCodeInvoker.set(stringIndex, byteCodeEntity, "abc");
        varHandleInvoker.set(stringIndex, varHandleEntity, "abc");
        accessors.set(stringIndex, aggregateEntity, "abc");

        assertEquals(111, byteCodeInvoker.getInt(intIndex, byteCodeEntity));
        assertEquals(111, varHandleInvoker.getInt(intIndex, varHandleEntity));
        assertEquals(111, accessors.getInt(intIndex, aggregateEntity));
        assertEquals("abc", byteCodeInvoker.get(stringIndex, byteCodeEntity));
        assertEquals("abc", varHandleInvoker.get(stringIndex, varHandleEntity));
        assertEquals("abc", accessors.get(stringIndex, aggregateEntity));
    }

    /**
     * FT-015：同名字段遮蔽后按名称查询命中当前类字段，父类字段保持不变。
     */
    @Test
    void ft015_shadowedFieldResolvesToCurrentClass() {
        FieldAccessors childAccessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class).value());
        int getterIndex = childAccessors.getFieldGetterIndexByName("publicField");
        int setterIndex = childAccessors.getFieldSetterIndexByName("publicField");
        assertTrue(getterIndex >= 0 && setterIndex >= 0);

        ChildEntity child = new ChildEntity();
        assertEquals("child-public", childAccessors.get(getterIndex, child));
        childAccessors.set(setterIndex, child, "new-child-public");
        assertEquals("new-child-public", childAccessors.get(getterIndex, child));

        FieldAccessors parentAccessors = Objects.requireNonNull(FieldAccessors.of(ParentEntity.class).value());
        assertEquals("parent-public", parentAccessors.get(parentAccessors.getFieldGetterIndexByName("publicField"),
                new ParentEntity()));
    }

    /**
     * FT-016：transient 字段按普通字段查询、写入并读回。
     */
    @Test
    void ft016_transientFieldIsTreatedAsNormalField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ModifierFieldEntity.class).value());
        int getterIndex = accessors.getFieldGetterIndexByName("transientField");
        int setterIndex = accessors.getFieldSetterIndexByName("transientField");
        assertTrue(getterIndex >= 0 && setterIndex >= 0, "transient 字段应进入索引且可写");

        ModifierFieldEntity entity = new ModifierFieldEntity();
        accessors.setInt(setterIndex, entity, 33);
        assertEquals(33, accessors.getInt(getterIndex, entity));
    }

    /**
     * FT-017：按反射字段对象查询与按名查询一致。
     */
    @Test
    void ft017_getFieldGetterIndexByFieldMatchesNameQuery() throws Exception {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        Field field = AllTypesFieldTestEntity.class.getDeclaredField("intField");
        int index = accessors.getFieldGetterIndexByField(field);
        assertTrue(index >= 0);
        assertEquals(accessors.getFieldGetterIndexByName("intField"), index);
        assertEquals(0, accessors.getInt(index, new AllTypesFieldTestEntity()));
    }

    /**
     * FT-018：按反射字段对象查询可写字段 setter 索引并写入读回。
     */
    @Test
    void ft018_getFieldSetterIndexByFieldMatchesNameQuery() throws Exception {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        Field field = AllTypesFieldTestEntity.class.getDeclaredField("stringField");
        int index = accessors.getFieldSetterIndexByField(field);
        assertTrue(index >= 0);
        assertEquals(accessors.getFieldSetterIndexByName("stringField"), index);
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        accessors.set(index, entity, "by-field");
        assertEquals("by-field", accessors.get(index, entity));
    }

    /**
     * FT-019：反射字段对象精确匹配区分遮蔽字段。
     */
    @Test
    void ft019_getFieldGetterIndexByFieldDistinguishesShadowedField() throws Exception {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class).value());
        Field childField = ChildEntity.class.getDeclaredField("publicField");
        Field parentField = ParentEntity.class.getDeclaredField("publicField");
        assertTrue(accessors.getFieldGetterIndexByField(childField) >= 0);
        assertEquals(accessors.getFieldGetterIndexByName("publicField"), accessors.getFieldGetterIndexByField(childField));
        assertEquals(-1, accessors.getFieldGetterIndexByField(parentField));
    }
}
