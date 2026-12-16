package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.EmptyFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.FinalFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.LargeFieldsEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ModifierFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ParentEntity;
import io.github.archtiger.bytebean.core.fixtures.field.SameNameDescriptorFieldGenerator;
import io.github.archtiger.bytebean.core.fixtures.field.SameNameDiffTypeChildEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeepChildEntity;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import io.github.archtiger.bytebean.core.support.model.Holder;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FieldAccessors} 完整功能测试（FT-001 ~ FT-024）。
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
        int index = firstAccessors.getterIndexOfName("intField");
        assertEquals(index, secondAccessors.getterIndexOfName("intField"));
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
        int index = accessors.getterIndexOfName("intField");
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
        int index = accessors.getterIndexOfName("field1");
        accessors.set(index, entity, 999);
        assertEquals(999, accessors.get(index, entity));
    }

    /**
     * FT-006：getterIndexOfName 按字段名精确匹配并返回可用于读取的索引。
     */
    @Test
    void ft006_getterIndexOfNameMatchesExistingField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        int index = accessors.getterIndexOfName("intField");
        assertTrue(index >= 0, "存在的字段应返回有效索引");
        assertEquals(0, accessors.getInt(index, new AllTypesFieldTestEntity()));
    }

    /**
     * FT-007：getterIndexOfName 对不存在字段返回 -1。
     */
    @Test
    void ft007_getterIndexOfNameReturnsMinusOneForMissingField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        assertEquals(-1, accessors.getterIndexOfName("nonExistent"));
    }

    /**
     * FT-008：final 字段 getter 索引有效，setter 索引为 -1。
     */
    @Test
    void ft008_finalFieldHasGetterIndexButNoSetterIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(FinalFieldEntity.class).value());
        int getterIndex = accessors.getterIndexOfName("finalField");
        assertTrue(getterIndex >= 0, "final 字段应可读");
        assertEquals(-1, accessors.setterIndexOfName("finalField"), "final 字段不可写");
        assertEquals(100, accessors.getInt(getterIndex, new FinalFieldEntity()));
    }

    /**
     * FT-009：可写字段的 setter 索引有效，写入后可读回。
     */
    @Test
    void ft009_writableFieldSetterIndexCanWriteAndReadBack() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        int setterIndex = accessors.setterIndexOfName("intField");
        assertTrue(setterIndex >= 0, "可写字段应返回有效 setter 索引");

        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        accessors.setInt(setterIndex, entity, 777);
        assertEquals(777, accessors.getInt(accessors.getterIndexOfName("intField"), entity));
    }

    /**
     * FT-010：统一索引读取子类 private 字段。
     */
    @Test
    void ft010_readChildPrivateFieldViaUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class).value());
        int index = accessors.getterIndexOfName("childField");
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

        assertEquals("parent-public-only", accessors.get(accessors.getterIndexOfName("publicOnly"), entity));
        assertEquals(10, accessors.getInt(accessors.getterIndexOfName("protectedField"), entity));
        assertEquals("parent-private", accessors.get(accessors.getterIndexOfName("privateField"), entity));
    }

    /**
     * FT-012：统一索引写入引用类型字段后读回正确。
     */
    @Test
    void ft012_writeThenReadStringFieldViaUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        int setterIndex = accessors.setterIndexOfName("stringField");
        accessors.set(setterIndex, entity, "hello");
        assertEquals("hello", accessors.get(accessors.getterIndexOfName("stringField"), entity));
    }

    /**
     * FT-013：8 种基本类型与引用类型的特化入口经统一索引读写正确。
     */
    @Test
    void ft013_specializedApisReadAndWriteViaUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        int byteIndex = accessors.setterIndexOfName("byteField");
        accessors.setByte(byteIndex, entity, (byte) 127);
        assertEquals((byte) 127, accessors.getByte(accessors.getterIndexOfName("byteField"), entity));

        int shortIndex = accessors.setterIndexOfName("shortField");
        accessors.setShort(shortIndex, entity, (short) 32767);
        assertEquals((short) 32767, accessors.getShort(accessors.getterIndexOfName("shortField"), entity));

        int intIndex = accessors.setterIndexOfName("intField");
        accessors.setInt(intIndex, entity, 2147483647);
        assertEquals(2147483647, accessors.getInt(accessors.getterIndexOfName("intField"), entity));

        int longIndex = accessors.setterIndexOfName("longField");
        accessors.setLong(longIndex, entity, 9999999999L);
        assertEquals(9999999999L, accessors.getLong(accessors.getterIndexOfName("longField"), entity));

        int floatIndex = accessors.setterIndexOfName("floatField");
        accessors.setFloat(floatIndex, entity, 3.14f);
        assertEquals(3.14f, accessors.getFloat(accessors.getterIndexOfName("floatField"), entity), 0.0001f);

        int doubleIndex = accessors.setterIndexOfName("doubleField");
        accessors.setDouble(doubleIndex, entity, 2.718281828);
        assertEquals(2.718281828, accessors.getDouble(accessors.getterIndexOfName("doubleField"), entity), 0.000001);

        int booleanIndex = accessors.setterIndexOfName("booleanField");
        accessors.setBoolean(booleanIndex, entity, true);
        assertTrue(accessors.getBoolean(accessors.getterIndexOfName("booleanField"), entity));

        int charIndex = accessors.setterIndexOfName("charField");
        accessors.setChar(charIndex, entity, 'Z');
        assertEquals('Z', accessors.getChar(accessors.getterIndexOfName("charField"), entity));

        int objectIndex = accessors.setterIndexOfName("stringField");
        accessors.set(objectIndex, entity, "specialized-works");
        assertEquals("specialized-works", accessors.get(accessors.getterIndexOfName("stringField"), entity));
    }

    /**
     * FT-014：两条实现路径经聚合层读写同名字段，读回值一致。
     */
    @Test
    void ft014_bothPathsProduceEquivalentReadbackValues() {
        RawFieldInvoker byteCodeInvoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        FieldVarHandleInvoker varHandleInvoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        assertNotNull(byteCodeInvoker);
        assertNotNull(varHandleInvoker);

        int intIndex = accessors.getterIndexOfName("intField");
        int stringIndex = accessors.getterIndexOfName("stringField");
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
        int getterIndex = childAccessors.getterIndexOfName("publicField");
        int setterIndex = childAccessors.setterIndexOfName("publicField");
        assertTrue(getterIndex >= 0 && setterIndex >= 0);

        ChildEntity child = new ChildEntity();
        assertEquals("child-public", childAccessors.get(getterIndex, child));
        childAccessors.set(setterIndex, child, "new-child-public");
        assertEquals("new-child-public", childAccessors.get(getterIndex, child));

        FieldAccessors parentAccessors = Objects.requireNonNull(FieldAccessors.of(ParentEntity.class).value());
        assertEquals("parent-public", parentAccessors.get(parentAccessors.getterIndexOfName("publicField"),
                new ParentEntity()));
    }

    /**
     * FT-016：transient 字段按普通字段查询、写入并读回。
     */
    @Test
    void ft016_transientFieldIsTreatedAsNormalField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ModifierFieldEntity.class).value());
        int getterIndex = accessors.getterIndexOfName("transientField");
        int setterIndex = accessors.setterIndexOfName("transientField");
        assertTrue(getterIndex >= 0 && setterIndex >= 0, "transient 字段应进入索引且可写");

        ModifierFieldEntity entity = new ModifierFieldEntity();
        accessors.setInt(setterIndex, entity, 33);
        assertEquals(33, accessors.getInt(getterIndex, entity));
    }

    /**
     * FT-017：按反射字段对象查询与按名查询一致。
     */
    @Test
    void ft017_getterIndexOfFieldMatchesNameQuery() throws Exception {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        Field field = AllTypesFieldTestEntity.class.getDeclaredField("intField");
        int index = accessors.getterIndexOfField(field);
        assertTrue(index >= 0);
        assertEquals(accessors.getterIndexOfName("intField"), index);
        assertEquals(0, accessors.getInt(index, new AllTypesFieldTestEntity()));
    }

    /**
     * FT-018：按反射字段对象查询可写字段 setter 索引并写入读回。
     */
    @Test
    void ft018_setterIndexOfFieldMatchesNameQuery() throws Exception {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        Field field = AllTypesFieldTestEntity.class.getDeclaredField("stringField");
        int index = accessors.setterIndexOfField(field);
        assertTrue(index >= 0);
        assertEquals(accessors.setterIndexOfName("stringField"), index);
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        accessors.set(index, entity, "by-field");
        assertEquals("by-field", accessors.get(index, entity));
    }

    /**
     * FT-019：反射字段对象精确匹配区分遮蔽字段。
     */
    @Test
    void ft019_getterIndexOfFieldDistinguishesShadowedField() throws Exception {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class).value());
        Field childField = ChildEntity.class.getDeclaredField("publicField");
        Field parentField = ParentEntity.class.getDeclaredField("publicField");
        int byName = accessors.getterIndexOfName("publicField");
        assertTrue(byName >= 0);
        assertEquals(byName, accessors.getterIndexOfField(childField));
        int parentIndex = accessors.getterIndexOfField(parentField);
        assertTrue(parentIndex >= 0);
        assertNotEquals(byName, parentIndex);

        ChildEntity entity = new ChildEntity();
        entity.publicField = "child-value";
        accessors.set(parentIndex, entity, "parent-value");
        assertEquals("child-value", entity.publicField);
        assertEquals("parent-value", ((ParentEntity) entity).publicField);
    }

    /**
     * FT-020：字节码路径创建失败时回退到 VarHandle，调用方 API 与读写语义不变。
     * <p>
     * 大规模夹具的字段数超过字节码生成阈值，{@code FieldByteCodeInvoker.of} 返回 null；
     * 聚合入口仍应返回非空 Holder，按名查询与统一索引读写结果与直接访问一致。
     */
    @Test
    void ft020_byteCodeFailureFallsBackToVarHandle() {
        assertNull(FieldByteCodeInvoker.of(LargeFieldsEntity.class),
                "超过字节码生成阈值时基础字节码 invoker 应创建失败");

        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(LargeFieldsEntity.class).value());
        int index = accessors.getterIndexOfName("field1");
        assertTrue(index >= 0);

        LargeFieldsEntity entity = new LargeFieldsEntity();
        accessors.set(index, entity, 456);
        assertEquals(456, accessors.get(index, entity));
        assertEquals(456, entity.field1);
    }

    /**
     * FT-021：父子同名异类型字段按名命中子类，按名 + 类型分别命中两处声明。
     */
    @Test
    void ft021_nameAndTypeQueryHitFirstMatch() throws Exception {
        FieldAccessors accessors = Objects.requireNonNull(
                FieldAccessors.of(SameNameDiffTypeChildEntity.class).value());

        int childByType = accessors.getterIndexOfNameAndType("dup", int.class);
        int parentByType = accessors.getterIndexOfNameAndType("dup", String.class);
        int childByName = accessors.getterIndexOfName("dup");

        assertTrue(childByType >= 0 && parentByType >= 0);
        assertNotEquals(childByType, parentByType, "同名异类型的父子字段应各占一个索引");
        assertEquals(childByType, childByName, "按名应命中统一索引最小的子类声明");
        assertEquals(childByType, accessors.setterIndexOfNameAndType("dup", int.class));
        assertEquals(parentByType, accessors.setterIndexOfNameAndType("dup", String.class));
        assertEquals(childByType, accessors.setterIndexOfName("dup"));
    }

    /**
     * FT-022：三层同名字段按名命中最新声明，三个字段对象各得独立索引。
     */
    @Test
    void ft022_deepShadowedFieldHitsNewestDeclaration() throws Exception {
        FieldAccessors accessors = Objects.requireNonNull(
                FieldAccessors.of(ResolverDeepChildEntity.class).value());

        int deep = accessors.getterIndexOfField(ResolverDeepChildEntity.class.getDeclaredField("publicField"));
        int middle = accessors.getterIndexOfField(
                ResolverDeepChildEntity.class.getSuperclass().getDeclaredField("publicField"));
        int top = accessors.getterIndexOfField(
                ResolverDeepChildEntity.class.getSuperclass().getSuperclass().getDeclaredField("publicField"));

        assertTrue(deep >= 0 && middle >= 0 && top >= 0);
        assertEquals(3, new java.util.LinkedHashSet<>(java.util.List.of(deep, middle, top)).size(),
                "三层同名字段应各占一个索引");
        assertEquals(deep, accessors.getterIndexOfName("publicField"), "按名应命中最新声明");
        assertEquals(deep, Math.min(deep, Math.min(middle, top)), "最新声明应位于统一索引最前");
    }

    /**
     * FT-023：反查字段名与按名查询互逆，父子同名字段各返回自身名称。
     */
    @Test
    void ft023_fieldNameOfInvertsNameQuery() {
        FieldAccessors accessors = Objects.requireNonNull(
                FieldAccessors.of(SameNameDiffTypeChildEntity.class).value());

        int childIndex = accessors.getterIndexOfNameAndType("dup", int.class);
        int parentIndex = accessors.getterIndexOfNameAndType("dup", String.class);

        assertTrue(childIndex >= 0 && parentIndex >= 0 && childIndex != parentIndex);
        assertEquals("dup", accessors.fieldNameOf(childIndex));
        assertEquals("dup", accessors.fieldNameOf(parentIndex));
        assertEquals(childIndex, Math.min(childIndex, parentIndex), "按名应命中子类声明");
        assertEquals(childIndex, accessors.getterIndexOfName(accessors.fieldNameOf(childIndex)));
        assertEquals(7, accessors.getInt(childIndex, new SameNameDiffTypeChildEntity()));
        assertEquals("parent-dup", accessors.get(parentIndex, new SameNameDiffTypeChildEntity()));
    }

    /**
     * FT-024：同一声明类中同名但描述符不同的字段分别路由，不发生覆盖或串写。
     */
    @Test
    void ft024_sameNameDifferentDescriptorsRouteToOwnFields() throws Exception {
        final SameNameDescriptorFieldGenerator.GeneratedClasses generated =
                SameNameDescriptorFieldGenerator.generate();
        final Class<?> baseClass = generated.baseClass();
        final Class<?> childClass = generated.childClass();
        final Field intField = declaredFieldByType(baseClass, int.class);
        final Field longField = declaredFieldByType(baseClass, long.class);
        final Object entity = childClass.getDeclaredConstructor().newInstance();

        final FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(childClass).value());
        final int intIndex = accessors.getterIndexOfField(intField);
        final int longIndex = accessors.getterIndexOfField(longField);

        assertTrue(intIndex >= 0 && longIndex >= 0);
        assertNotEquals(intIndex, longIndex);
        assertEquals(intIndex, accessors.getterIndexOfNameAndType("dup", int.class));
        assertEquals(longIndex, accessors.getterIndexOfNameAndType("dup", long.class));
        assertEquals(intIndex, accessors.setterIndexOfField(intField));
        assertEquals(longIndex, accessors.setterIndexOfField(longField));
        assertEquals(intIndex, accessors.getterIndexOfName("dup"), "按名查询仍命中类型排序靠前的 int 字段");

        accessors.set(intIndex, entity, 111);
        accessors.set(longIndex, entity, 222L);
        assertEquals(111, accessors.getInt(intIndex, entity));
        assertEquals(222L, accessors.getLong(longIndex, entity));
        assertEquals(111, accessors.get(intIndex, entity));
        assertEquals(222L, accessors.get(longIndex, entity));
        assertEquals(111, intField.getInt(entity));
        assertEquals(222L, longField.getLong(entity));

        accessors.setInt(intIndex, entity, 333);
        accessors.setLong(longIndex, entity, 444L);
        assertEquals(333, intField.getInt(entity));
        assertEquals(444L, longField.getLong(entity));
    }

    private static Field declaredFieldByType(Class<?> declaringClass, Class<?> type) {
        for (Field field : declaringClass.getDeclaredFields()) {
            if (field.getType() == type) {
                return field;
            }
        }
        throw new AssertionError("缺少类型为 " + type + " 的测试字段");
    }
}
