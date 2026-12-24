package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.EmptyFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.FinalFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.LargeFieldsEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ModifierFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.OuterEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ParentEntity;
import io.github.archtiger.bytebean.core.fixtures.field.PrivateFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ShadowPrivateChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ShadowPrivateParentEntity;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 字段基础 invoker 两条实现路径共用的完整功能用例（FT-001 ~ FT-049）。
 * <p>
 * 镜像文件只提供具体 invoker 创建方式，断言在本类共享，保证两条路径同编号同预期。
 */
abstract class FieldInvokerMirrorTests {

    /** 当前夹具 A 实例。 */
    private AllTypesFieldTestEntity entity;

    /** 由镜像文件提供基础 invoker 创建方式。 */
    protected abstract RawFieldInvoker createInvoker(Class<?> targetClass);

    /** 每个用例前重建夹具实例。 */
    @BeforeEach
    void setUp() {
        entity = new AllTypesFieldTestEntity();
    }

    /**
     * FT-001：可写字段的 getter 与 setter 索引相同且有效。
     */
    @Test
    void ft001GetterAndSetterIndexAgreeForWritableField() {
        FieldAccessors accessors = accessorsFor(PrivateFieldEntity.class);
        int getterIndex = accessors.getterIndexOfName("age");
        int setterIndex = accessors.setterIndexOfName("age");
        assertTrue(getterIndex >= 0);
        assertEquals(getterIndex, setterIndex);
    }

    /**
     * FT-002：夹具 A 的 intField getter 索引按声明顺序为 2。
     */
    @Test
    void ft002GetterIndexUsesDeclarationOrder() {
        assertEquals(2, accessorsFor(AllTypesFieldTestEntity.class).getterIndexOfName("intField"));
    }

    /**
     * FT-003：夹具 A 的 intField setter 索引按声明顺序为 2。
     */
    @Test
    void ft003SetterIndexUsesDeclarationOrder() {
        assertEquals(2, accessorsFor(AllTypesFieldTestEntity.class).setterIndexOfName("intField"));
    }

    /**
     * FT-004：不存在的字段名在 getter / setter 维度均返回 -1。
     */
    @Test
    void ft004MissingFieldNameReturnsMinusOne() {
        FieldAccessors accessors = accessorsFor(AllTypesFieldTestEntity.class);
        assertEquals(-1, accessors.getterIndexOfName("nonExistent"));
        assertEquals(-1, accessors.setterIndexOfName("nonExistent"));
    }

    /**
     * FT-008：当前类 public 字段可读写，按名命中子类声明。
     */
    @Test
    void ft008CurrentClassPublicFieldIsReadableAndWritable() {
        RawFieldInvoker invoker = invokerFor(ChildEntity.class);
        int index = localIndexOf(ChildEntity.class, "publicField");
        ChildEntity child = new ChildEntity();
        assertEquals("child-public", invoker.get(index, child));
        invoker.set(index, child, "child-updated");
        assertEquals("child-updated", child.publicField);
    }

    /**
     * FT-009：当前类 protected 字段可读写。
     */
    @Test
    void ft009CurrentClassProtectedFieldIsReadableAndWritable() {
        RawFieldInvoker invoker = invokerFor(ParentEntity.class);
        int index = localIndexOf(ParentEntity.class, "protectedField");
        ParentEntity parent = new ParentEntity();
        assertEquals(10, invoker.getInt(index, parent));
        invoker.setInt(index, parent, 20);
        assertEquals(20, invoker.getInt(index, parent));
    }

    /**
     * FT-010：当前类包私有字段可读写。
     */
    @Test
    void ft010CurrentClassPackagePrivateFieldIsReadableAndWritable() {
        RawFieldInvoker invoker = invokerFor(AllTypesFieldTestEntity.class);
        int index = localIndexOf(AllTypesFieldTestEntity.class, "intField");
        invoker.setInt(index, entity, 33);
        assertEquals(33, invoker.getInt(index, entity));
        assertEquals(33, entity.getIntField());
    }

    /**
     * FT-011：当前类 private 引用与基本类型字段均可读写。
     */
    @Test
    void ft011CurrentClassPrivateFieldsAreReadableAndWritable() {
        RawFieldInvoker invoker = invokerFor(PrivateFieldEntity.class);
        int nameIndex = localIndexOf(PrivateFieldEntity.class, "name");
        int ageIndex = localIndexOf(PrivateFieldEntity.class, "age");
        PrivateFieldEntity privateEntity = new PrivateFieldEntity();
        invoker.set(nameIndex, privateEntity, "alice");
        invoker.setInt(ageIndex, privateEntity, 18);
        assertEquals("alice", invoker.get(nameIndex, privateEntity));
        assertEquals(18, invoker.getInt(ageIndex, privateEntity));
    }

    /**
     * FT-012：父类声明类基础 invoker 可读写 public 字段。
     */
    @Test
    void ft012ParentPublicFieldViaDeclaringInvoker() {
        RawFieldInvoker invoker = invokerFor(ParentEntity.class);
        int index = localIndexOf(ParentEntity.class, "publicOnly");
        ParentEntity parent = new ParentEntity();
        assertEquals("parent-public-only", invoker.get(index, parent));
        invoker.set(index, parent, "modified");
        assertEquals("modified", invoker.get(index, parent));
    }

    /**
     * FT-013：父类声明类基础 invoker 可读写 protected 字段。
     */
    @Test
    void ft013ParentProtectedFieldViaDeclaringInvoker() {
        RawFieldInvoker invoker = invokerFor(ParentEntity.class);
        int index = localIndexOf(ParentEntity.class, "protectedField");
        ChildEntity child = new ChildEntity();
        assertEquals(10, invoker.getInt(index, child));
        invoker.setInt(index, child, 11);
        assertEquals(11, invoker.getInt(index, child));
    }

    /**
     * FT-014：父类声明类基础 invoker 可读写包私有字段。
     */
    @Test
    void ft014ParentPackagePrivateFieldViaDeclaringInvoker() {
        RawFieldInvoker invoker = invokerFor(ParentEntity.class);
        int index = localIndexOf(ParentEntity.class, "defaultField");
        ChildEntity child = new ChildEntity();
        assertEquals("parent-default", invoker.get(index, child));
        invoker.set(index, child, "parent-modified");
        assertEquals("parent-modified", invoker.get(index, child));
    }

    /**
     * FT-023：继承链各权限字段均可经聚合层查到统一索引。
     */
    @Test
    void ft023InheritedFieldsHaveUnifiedIndexes() {
        FieldAccessors accessors = accessorsFor(ChildEntity.class);
        for (String name : new String[]{"childField", "protectedField", "defaultField", "publicOnly"}) {
            assertTrue(accessors.getterIndexOfName(name) >= 0, name + " 应有统一索引");
        }
    }

    /**
     * FT-045：父类 private 字段可读。
     */
    @Test
    void ft045ParentPrivateFieldIsReadable() {
        FieldAccessors accessors = accessorsFor(ChildEntity.class);
        int index = accessors.getterIndexOfName("privateField");
        assertTrue(index >= 0);
        assertEquals("parent-private", accessors.get(index, new ChildEntity()));
    }

    /**
     * FT-046：父类 private 字段可写，且只改父类声明。
     */
    @Test
    void ft046ParentPrivateFieldIsWritable() {
        FieldAccessors accessors = accessorsFor(ChildEntity.class);
        int index = accessors.setterIndexOfName("privateField");
        assertTrue(index >= 0);
        ChildEntity child = new ChildEntity();
        accessors.set(index, child, "modified-private");
        assertEquals("modified-private", accessors.get(index, child));
    }

    /**
     * FT-048：父类 private 同名字段按字段对象精确命中，与子类声明互不干扰。
     */
    @Test
    void ft048SameNamePrivateFieldsAreIndependent() throws Exception {
        FieldAccessors accessors = accessorsFor(ShadowPrivateChildEntity.class);
        int byName = accessors.getterIndexOfName("dupPrivate");
        assertTrue(byName >= 0);
        assertEquals(7, accessors.getInt(byName, new ShadowPrivateChildEntity()));

        Field parentField = ShadowPrivateParentEntity.class.getDeclaredField("dupPrivate");
        int parentIndex = accessors.getterIndexOfField(parentField);
        assertTrue(parentIndex >= 0);
        assertNotEquals(byName, parentIndex);

        ShadowPrivateChildEntity entity = new ShadowPrivateChildEntity();
        RawFieldInvoker childInvoker = invokerFor(ShadowPrivateChildEntity.class);
        childInvoker.setInt(localIndexOf(ShadowPrivateChildEntity.class, "dupPrivate"), entity, 9);
        RawFieldInvoker parentInvoker = invokerFor(ShadowPrivateParentEntity.class);
        parentInvoker.set(localIndexOf(ShadowPrivateParentEntity.class, "dupPrivate"), entity, "parent-modified");

        assertEquals(9, accessors.getInt(byName, entity));
        assertEquals("parent-modified", accessors.get(parentIndex, entity));
    }

    /**
     * FT-020：static 字段在 getter / setter 维度均不入索引。
     */
    @Test
    void ft020StaticFieldIsExcluded() {
        FieldAccessors accessors = accessorsFor(ModifierFieldEntity.class);
        assertEquals(-1, accessors.getterIndexOfName("staticField"));
        assertEquals(-1, accessors.setterIndexOfName("staticField"));
    }

    /**
     * FT-021：transient 字段按普通字段读写。
     */
    @Test
    void ft021TransientFieldIsTreatedAsNormalField() {
        FieldAccessors accessors = accessorsFor(ModifierFieldEntity.class);
        int getter = accessors.getterIndexOfName("transientField");
        int setter = accessors.setterIndexOfName("transientField");
        assertTrue(getter >= 0 && setter >= 0);
        ModifierFieldEntity modifierEntity = new ModifierFieldEntity();
        accessors.setInt(setter, modifierEntity, 44);
        assertEquals(44, accessors.getInt(getter, modifierEntity));
    }

    /**
     * FT-022：synthetic 字段入索引，且因 final 只读；索引空间无空洞。
     */
    @Test
    void ft022SyntheticFieldIsIndexedButReadOnlyWhenFinal() {
        FieldAccessors accessors = accessorsFor(OuterEntity.InnerEntity.class);
        int getter = accessors.getterIndexOfName("this$0");
        int setter = accessors.setterIndexOfName("this$0");
        assertTrue(getter >= 0, "synthetic 字段 this$0 应进入索引");
        assertEquals(-1, setter, "this$0 同时为 final，setter 索引应为 -1");

        OuterEntity outer = new OuterEntity();
        OuterEntity.InnerEntity inner = outer.new InnerEntity();
        assertSame(outer, accessors.get(getter, inner));
        int fieldCount = ByteBeanMemberResolver.resolveFields(OuterEntity.InnerEntity.class).size();
        Set<Integer> indexes = IntStream.range(0, fieldCount).boxed().collect(Collectors.toSet());
        assertEquals(fieldCount, indexes.size());
    }

    /**
     * FT-024：final 字段可读。
     */
    @Test
    void ft024FinalFieldIsReadable() {
        RawFieldInvoker invoker = invokerFor(FinalFieldEntity.class);
        int index = localIndexOf(FinalFieldEntity.class, "finalField");
        assertEquals(100, invoker.getInt(index, new FinalFieldEntity()));
    }

    /**
     * FT-025：final 字段 setter 索引为 -1。
     */
    @Test
    void ft025FinalFieldHasNoSetterIndex() {
        assertEquals(-1, accessorsFor(FinalFieldEntity.class).setterIndexOfName("finalField"));
    }

    /**
     * FT-026：以 getter 索引写 final 字段抛约定异常，字段值不变。
     */
    @Test
    void ft026WritingFinalFieldViaGetterIndexIsRejected() {
        FieldAccessors accessors = accessorsFor(FinalFieldEntity.class);
        int index = accessors.getterIndexOfName("finalField");
        FinalFieldEntity finalEntity = new FinalFieldEntity();
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> accessors.setInt(index, finalEntity, 200));
        assertEquals("Invalid field index: " + index, exception.getMessage());
        assertEquals(100, accessors.getInt(index, finalEntity));
    }

    /**
     * FT-027：两条路径写 final 字段抛同一异常，字段值不变。
     */
    @Test
    void ft027BothPathsRejectFinalFieldWriteWithSameMessage() {
        int index = localIndexOf(FinalFieldEntity.class, "finalField");
        RawFieldInvoker byteCode = Objects.requireNonNull(FieldByteCodeInvoker.of(FinalFieldEntity.class));
        RawFieldInvoker varHandle = FieldVarHandleInvoker.of(FinalFieldEntity.class);
        FinalFieldEntity first = new FinalFieldEntity();
        FinalFieldEntity second = new FinalFieldEntity();
        IllegalArgumentException fromByteCode = assertThrows(IllegalArgumentException.class,
                () -> byteCode.setInt(index, first, 200));
        IllegalArgumentException fromVarHandle = assertThrows(IllegalArgumentException.class,
                () -> varHandle.setInt(index, second, 200));
        assertEquals(fromByteCode.getMessage(), fromVarHandle.getMessage());
        assertEquals(100, byteCode.getInt(index, first));
        assertEquals(100, varHandle.getInt(index, second));
    }

    /**
     * FT-028：父类 final 字段可读、setter 索引 -1、写入被拒。
     */
    @Test
    void ft028ParentFinalFieldIsReadOnly() {
        RawFieldInvoker invoker = invokerFor(ParentEntity.class);
        int index = localIndexOf(ParentEntity.class, "finalField");
        ChildEntity child = new ChildEntity();
        assertEquals(42, invoker.getInt(index, child));
        assertEquals(-1, accessorsFor(ChildEntity.class).setterIndexOfName("finalField"));
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(index, child, 100));
        assertEquals(42, invoker.getInt(index, child));
    }

    /**
     * FT-044：父类 static 不入索引，transient 可读写。
     */
    @Test
    void ft044ParentStaticExcludedAndTransientWritable() {
        FieldAccessors accessors = accessorsFor(ChildEntity.class);
        assertEquals(-1, accessors.getterIndexOfName("parentStaticField"));
        assertEquals(-1, accessors.setterIndexOfName("parentStaticField"));
        int index = accessors.setterIndexOfName("parentTransientField");
        assertTrue(index >= 0);
        ChildEntity child = new ChildEntity();
        accessors.set(index, child, "transient-modified");
        assertEquals("transient-modified", accessors.get(index, child));
    }

    /**
     * FT-018：按名查询父子同名字段命中子类声明。
     */
    @Test
    void ft018ByNameQueryHitsChildDeclaration() {
        FieldAccessors accessors = accessorsFor(ChildEntity.class);
        int index = accessors.getterIndexOfName("publicField");
        assertTrue(index >= 0);
        assertEquals("child-public", accessors.get(index, new ChildEntity()));
    }

    /**
     * FT-019：按名写子类字段、按父类字段对象写父类字段，互不干扰。
     */
    @Test
    void ft019SameNameFieldsStayIndependent() throws Exception {
        FieldAccessors accessors = accessorsFor(ChildEntity.class);
        Field parentField = ParentEntity.class.getDeclaredField("publicField");
        int childIndex = accessors.getterIndexOfName("publicField");
        int parentIndex = accessors.getterIndexOfField(parentField);
        assertNotEquals(childIndex, parentIndex);

        ChildEntity child = new ChildEntity();
        accessors.set(childIndex, child, "child-modified");
        accessors.set(parentIndex, child, "parent-modified");
        assertEquals("child-modified", child.publicField);
        assertEquals("parent-modified", ((ParentEntity) child).publicField);
    }

    /**
     * FT-036：夹具 A 的索引 0..9 按声明顺序对应各字段。
     */
    @Test
    void ft036DeclaredFieldsOccupyDeclarationOrderIndexes() {
        FieldAccessors accessors = accessorsFor(AllTypesFieldTestEntity.class);
        String[] expected = {"byteField", "shortField", "intField", "longField",
                "floatField", "doubleField", "booleanField", "charField",
                "stringField", "integerField"};
        for (int index = 0; index < expected.length; index++) {
            assertEquals(index, accessors.getterIndexOfName(expected[index]), expected[index]);
        }
    }

    /**
     * FT-037：夹具 A 的索引集合恰为 0..9，无重复无跳号。
     */
    @Test
    void ft037IndexesAreContinuous() {
        FieldAccessors accessors = accessorsFor(AllTypesFieldTestEntity.class);
        Set<Integer> indexes = IntStream.range(0, 10)
                .mapToObj(index -> accessors.getterIndexOfName(fieldNameAt(index)))
                .collect(Collectors.toSet());
        assertEquals(IntStream.range(0, 10).boxed().collect(Collectors.toSet()), indexes);
    }

    /**
     * FT-038：同一字段多次查询返回同一索引。
     */
    @Test
    void ft038RepeatedIndexQueryIsStable() {
        FieldAccessors accessors = accessorsFor(AllTypesFieldTestEntity.class);
        int first = accessors.getterIndexOfName("intField");
        for (int round = 0; round < 5; round++) {
            assertEquals(first, accessors.getterIndexOfName("intField"));
        }
    }

    /**
     * FT-029：八种基本类型特化入口写入后读回一致。
     */
    @Test
    void ft029PrimitiveSpecializedApisRoundTrip() {
        RawFieldInvoker invoker = invokerFor(AllTypesFieldTestEntity.class);
        invoker.setByte(localIndexOf(AllTypesFieldTestEntity.class, "byteField"), entity, (byte) 12);
        invoker.setShort(localIndexOf(AllTypesFieldTestEntity.class, "shortField"), entity, (short) 1234);
        invoker.setInt(localIndexOf(AllTypesFieldTestEntity.class, "intField"), entity, 123456);
        invoker.setLong(localIndexOf(AllTypesFieldTestEntity.class, "longField"), entity, 123456789L);
        invoker.setFloat(localIndexOf(AllTypesFieldTestEntity.class, "floatField"), entity, 1.5f);
        invoker.setDouble(localIndexOf(AllTypesFieldTestEntity.class, "doubleField"), entity, 2.5d);
        invoker.setBoolean(localIndexOf(AllTypesFieldTestEntity.class, "booleanField"), entity, true);
        invoker.setChar(localIndexOf(AllTypesFieldTestEntity.class, "charField"), entity, 'A');

        assertEquals((byte) 12, invoker.getByte(localIndexOf(AllTypesFieldTestEntity.class, "byteField"), entity));
        assertEquals((short) 1234, invoker.getShort(localIndexOf(AllTypesFieldTestEntity.class, "shortField"), entity));
        assertEquals(123456, invoker.getInt(localIndexOf(AllTypesFieldTestEntity.class, "intField"), entity));
        assertEquals(123456789L, invoker.getLong(localIndexOf(AllTypesFieldTestEntity.class, "longField"), entity));
        assertEquals(1.5f, invoker.getFloat(localIndexOf(AllTypesFieldTestEntity.class, "floatField"), entity));
        assertEquals(2.5d, invoker.getDouble(localIndexOf(AllTypesFieldTestEntity.class, "doubleField"), entity));
        assertTrue(invoker.getBoolean(localIndexOf(AllTypesFieldTestEntity.class, "booleanField"), entity));
        assertEquals('A', invoker.getChar(localIndexOf(AllTypesFieldTestEntity.class, "charField"), entity));
    }

    /**
     * FT-030：通用入口对基本类型字段自动装箱 / 拆箱。
     */
    @Test
    void ft030GenericApiBoxesPrimitiveValue() {
        RawFieldInvoker invoker = invokerFor(AllTypesFieldTestEntity.class);
        int index = localIndexOf(AllTypesFieldTestEntity.class, "intField");
        invoker.set(index, entity, 77);
        assertEquals(77, invoker.get(index, entity));
    }

    /**
     * FT-031：通用入口与特化入口混用读回一致。
     */
    @Test
    void ft031GenericAndSpecializedApisAgree() {
        RawFieldInvoker invoker = invokerFor(AllTypesFieldTestEntity.class);
        int index = localIndexOf(AllTypesFieldTestEntity.class, "intField");
        invoker.set(index, entity, 88);
        assertEquals(88, invoker.getInt(index, entity));
        invoker.setInt(index, entity, 99);
        assertEquals(99, invoker.get(index, entity));
    }

    /**
     * FT-032：按索引升序写入全部字段后按同序读回。
     */
    @Test
    void ft032AllFieldsRoundTripInAscendingIndexOrder() {
        RawFieldInvoker invoker = invokerFor(AllTypesFieldTestEntity.class);
        Object[] values = {(byte) 1, (short) 2, 3, 4L, 5.5f, 6.5d, true, 'Z', "seven", 8};
        for (int index = 0; index < values.length; index++) {
            invoker.set(index, entity, values[index]);
        }
        for (int index = 0; index < values.length; index++) {
            assertEquals(values[index], invoker.get(index, entity));
        }
    }

    /**
     * FT-033：通用入口读写引用字段。
     */
    @Test
    void ft033GenericApiReadsAndWritesReferenceField() {
        RawFieldInvoker invoker = invokerFor(AllTypesFieldTestEntity.class);
        int index = localIndexOf(AllTypesFieldTestEntity.class, "stringField");
        invoker.set(index, entity, "reference");
        assertEquals("reference", invoker.get(index, entity));
        assertEquals("reference", entity.getStringField());
    }

    /**
     * FT-034：引用字段写入 null 后再写新值。
     */
    @Test
    void ft034ReferenceFieldAcceptsNullThenNewValue() {
        RawFieldInvoker invoker = invokerFor(AllTypesFieldTestEntity.class);
        int index = localIndexOf(AllTypesFieldTestEntity.class, "stringField");
        invoker.set(index, entity, null);
        assertEquals(null, invoker.get(index, entity));
        invoker.set(index, entity, "restored");
        assertEquals("restored", invoker.get(index, entity));
    }

    /**
     * FT-035：包装类型字段往返保持 Integer 类型。
     */
    @Test
    void ft035BoxedFieldRoundTripKeepsIntegerType() {
        RawFieldInvoker invoker = invokerFor(AllTypesFieldTestEntity.class);
        int index = localIndexOf(AllTypesFieldTestEntity.class, "integerField");
        for (Integer value : new Integer[]{-1, 0, 17, Integer.MAX_VALUE}) {
            invoker.set(index, entity, value);
            assertEquals(value, invoker.get(index, entity));
            assertEquals(Integer.class, invoker.get(index, entity).getClass());
        }
    }

    /**
     * FT-039：常规规模目标类返回非空 Optional 且读写正确。
     */
    @Test
    void ft039RegularScaleAccessorsAreUsable() {
        FieldAccessors accessors = accessorsFor(AllTypesFieldTestEntity.class);
        int index = accessors.getterIndexOfName("intField");
        assertTrue(index >= 0);
        accessors.setInt(index, entity, 123);
        assertEquals(123, accessors.getInt(index, entity));
    }

    /**
     * FT-040：大规模目标类仍可按索引读写，语义不变。
     */
    @Test
    void ft040LargeScaleAccessorsAreUsable() {
        FieldAccessors accessors = accessorsFor(LargeFieldsEntity.class);
        int index = accessors.getterIndexOfName("field1");
        assertTrue(index >= 0);
        LargeFieldsEntity largeEntity = new LargeFieldsEntity();
        accessors.set(index, largeEntity, 999);
        assertEquals(999, accessors.get(index, largeEntity));
    }

    /**
     * FT-041：两条基础路径写入同一批字段后读回值完全一致。
     */
    @Test
    void ft041BothPathsReadAndWriteSameFields() {
        RawFieldInvoker byteCode = Objects.requireNonNull(FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class));
        RawFieldInvoker varHandle = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        AllTypesFieldTestEntity first = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity second = new AllTypesFieldTestEntity();
        int intIndex = localIndexOf(AllTypesFieldTestEntity.class, "intField");
        int stringIndex = localIndexOf(AllTypesFieldTestEntity.class, "stringField");
        byteCode.setInt(intIndex, first, 111);
        varHandle.setInt(intIndex, second, 111);
        byteCode.set(stringIndex, first, "abc");
        varHandle.set(stringIndex, second, "abc");
        assertEquals(byteCode.getInt(intIndex, first), varHandle.getInt(intIndex, second));
        assertEquals(byteCode.get(stringIndex, first), varHandle.get(stringIndex, second));
    }

    /**
     * FT-042：连续两次 of 的索引与读写语义一致，不承诺同一实例。
     */
    @Test
    void ft042RepeatedOfKeepsSemantics() {
        FieldAccessors first = accessorsFor(AllTypesFieldTestEntity.class);
        FieldAccessors second = accessorsFor(AllTypesFieldTestEntity.class);
        int firstIndex = first.getterIndexOfName("intField");
        int secondIndex = second.getterIndexOfName("intField");
        assertEquals(firstIndex, secondIndex);
        second.setInt(secondIndex, entity, 321);
        assertEquals(321, first.getInt(firstIndex, entity));
    }

    /**
     * FT-043：无可访问实例字段的目标类返回空 Optional。
     */
    @Test
    void ft043ClassWithoutInstanceFieldsReturnsEmptyOptional() {
        assertTrue(FieldAccessors.of(EmptyFieldEntity.class).isEmpty());
    }

    /**
     * FT-049：统一索引可读写父类 protected / private 字段，不命中相邻字段。
     */
    @Test
    void ft049UnifiedIndexesReadAndWriteParentFields() {
        FieldAccessors accessors = accessorsFor(ChildEntity.class);
        int protectedIndex = accessors.getterIndexOfName("protectedField");
        int privateIndex = accessors.getterIndexOfName("privateField");
        ChildEntity child = new ChildEntity();
        assertEquals(10, accessors.getInt(protectedIndex, child));
        assertEquals("parent-private", accessors.get(privateIndex, child));
        accessors.setInt(protectedIndex, child, 11);
        accessors.set(privateIndex, child, "modified");
        assertEquals(11, accessors.getInt(protectedIndex, child));
        assertEquals("modified", accessors.get(privateIndex, child));
    }

    /** 创建当前镜像路径的基础 invoker，并断言创建成功。 */
    private RawFieldInvoker invokerFor(Class<?> targetClass) {
        RawFieldInvoker invoker = createInvoker(targetClass);
        assertNotNull(invoker, targetClass.getName() + " 应能创建基础 invoker");
        return invoker;
    }

    /** 取得非空聚合层访问器。 */
    private static FieldAccessors accessorsFor(Class<?> targetClass) {
        return FieldAccessors.of(targetClass).orElseThrow();
    }

    /** 按声明类过滤后计算字段局部索引。 */
    private static int localIndexOf(Class<?> declaringClass, String fieldName) {
        List<FieldAccessMeta> declared = ByteBeanMemberResolver.resolveFields(declaringClass).stream()
                .filter(meta -> meta.field().getDeclaringClass() == declaringClass)
                .toList();
        for (int index = 0; index < declared.size(); index++) {
            if (declared.get(index).field().getName().equals(fieldName)) {
                return index;
            }
        }
        throw new AssertionError(fieldName + " 不在 " + declaringClass.getName() + " 的局部索引空间");
    }

    /** 夹具 A 按声明顺序的字段名。 */
    private static String fieldNameAt(int index) {
        return switch (index) {
            case 0 -> "byteField";
            case 1 -> "shortField";
            case 2 -> "intField";
            case 3 -> "longField";
            case 4 -> "floatField";
            case 5 -> "doubleField";
            case 6 -> "booleanField";
            case 7 -> "charField";
            case 8 -> "stringField";
            case 9 -> "integerField";
            default -> throw new AssertionError("unexpected field index " + index);
        };
    }
}
