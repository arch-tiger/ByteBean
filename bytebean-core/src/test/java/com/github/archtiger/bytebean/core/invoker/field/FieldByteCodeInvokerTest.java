package com.github.archtiger.bytebean.core.invoker.field;

import com.github.archtiger.bytebean.core.FieldInvokerFactory;
import com.github.archtiger.bytebean.core.fixtures.entity.Field1000Entity;
import com.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link FieldByteCodeInvoker} 完整功能测试。
 * <p>
 * 依据 {@code docs/core/FieldInvoker测试用例.md} 第一部分（用例编号 {@code FT-xxx}），
 * 覆盖字节码字段访问器在正常路径下的全部规则：索引映射、字段可见性采集、final 只读、
 * 基本类型专用 API、引用类型与装箱、字段排序与索引分配、策略选择与空字段。
 * <p>
 * 说明：字段索引由 {@link FieldInvokerFactory} 提供（两条实现路径共用同一份索引空间），
 * 本文件只关注 {@link FieldByteCodeInvoker} 自身的读写行为。
 * 极端边界用例见 {@link FieldByteCodeInvokerBoundaryTest}。
 */
class FieldByteCodeInvokerTest {

    // ==================== 夹具 A：全类型字段实体 ====================

    /** 夹具 A 实例，每个用例前重建，保证用例间互不影响。 */
    private AllTypesFieldTestEntity entity;

    // 夹具 A 各字段索引（按字段名升序），由 setUp 统一定位后复用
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
     * 每个用例前重建夹具 A 实例，并预解析全部字段索引。
     */
    @BeforeEach
    void setUp() {
        entity = new AllTypesFieldTestEntity();
        booleanFieldIndex = indexOf(AllTypesFieldTestEntity.class, "booleanField");
        byteFieldIndex = indexOf(AllTypesFieldTestEntity.class, "byteField");
        charFieldIndex = indexOf(AllTypesFieldTestEntity.class, "charField");
        doubleFieldIndex = indexOf(AllTypesFieldTestEntity.class, "doubleField");
        floatFieldIndex = indexOf(AllTypesFieldTestEntity.class, "floatField");
        intFieldIndex = indexOf(AllTypesFieldTestEntity.class, "intField");
        integerFieldIndex = indexOf(AllTypesFieldTestEntity.class, "integerField");
        longFieldIndex = indexOf(AllTypesFieldTestEntity.class, "longField");
        shortFieldIndex = indexOf(AllTypesFieldTestEntity.class, "shortField");
        stringFieldIndex = indexOf(AllTypesFieldTestEntity.class, "stringField");
    }

    // ==================== 夹具 ====================

    /**
     * 夹具 B：父类，覆盖 public / protected / default / private / final 字段。
     */
    static class Parent {
        /** 父类 public 字段（子类不遮蔽） */
        public String publicOnly = "parent-public-only";
        /** 父类 public 字段，与子类同名字段，用于验证遮蔽规则 */
        public String publicField = "parent-public";
        /** 父类 protected 字段 */
        protected int protectedField = 10;
        /** 父类 default 字段 */
        String defaultField = "parent-default";
        /** 父类 private 字段（子类不可见） */
        private String privateField = "parent-private";
        /** 父类 final 字段，只读，初值 42 */
        public final int finalField = 42;
    }

    /**
     * 夹具 C：子类，覆盖 private 字段与「遮蔽父类同名字段」的场景。
     */
    static class Child extends Parent {
        /** 子类 private 字段 */
        private String childField = "child";
        /** 与父类同名字段，子类声明应优先命中 */
        public String publicField = "child-public";
    }

    /**
     * 夹具 D：含 private 引用字段与 private 基本类型字段。
     */
    static class PrivateEntity {
        /** private 引用字段 */
        private String name;
        /** private 基本类型字段 */
        private int age;
    }

    /**
     * 夹具 E：含 final 基本类型字段与普通基本类型字段。
     */
    static class FinalEntity {
        /** final 字段，初值 100，可读不可写 */
        final int finalField = 100;
        /** 普通可写字段 */
        int normalField;
    }

    /**
     * 夹具 F：含 static / transient / 普通字段。
     */
    static class ModifierEntity {
        /** static 字段不进入索引空间 */
        static int staticField;
        /** transient 字段不进入索引空间 */
        transient int transientField;
        /** 普通字段，唯一进入索引的字段 */
        int normalField;
    }

    /**
     * 夹具 G：非静态内部类，隐含编译器生成的 synthetic final 字段 {@code this$0}。
     */
    static class Outer {
        /** 外部类实例字段，保证内部类可实例化 */
        int outerField;

        /** 内部类：含 synthetic this$0 与一个普通字段 */
        class Inner {
            /** 普通字段，保证 Inner 有可访问字段 */
            int x;
        }
    }

    /**
     * 夹具 H：不含任何实例字段（仅含 static 字段）。
     */
    static class EmptyEntity {
        /** 唯一字段为 static，不进入索引空间 */
        static int onlyStatic;
    }

    // ==================== 工具方法 ====================

    /**
     * 通过工厂获取目标类指定字段的 getter 索引。
     *
     * @param targetClass 目标类
     * @param fieldName   字段名
     * @return 字段索引，字段不存在时为 -1
     */
    private static int indexOf(Class<?> targetClass, String fieldName) {
        FieldInvokerFactory factory = FieldInvokerFactory.of(targetClass);
        assertNotNull(factory, "目标类应存在可访问字段：" + targetClass);
        return factory.getFieldGetterIndex(fieldName);
    }

    /**
     * 通过工厂获取目标类指定字段的 setter 索引。
     *
     * @param targetClass 目标类
     * @param fieldName   字段名
     * @return 可写字段索引，字段不存在或不可写时为 -1
     */
    private static int setterIndexOf(Class<?> targetClass, String fieldName) {
        FieldInvokerFactory factory = FieldInvokerFactory.of(targetClass);
        assertNotNull(factory, "目标类应存在可访问字段：" + targetClass);
        return factory.getFieldSetterIndex(fieldName);
    }

    // ==================== 1.1 字段索引与查询 ====================

    /**
     * FT-001：可写字段的 getter / setter 索引一致（共用同一份字段索引空间）。
     */
    @Test
    void ft001_getterAndSetterIndexAreEqualForWritableField() {
        int getterIndex = indexOf(PrivateEntity.class, "age");
        int setterIndex = setterIndexOf(PrivateEntity.class, "age");
        assertTrue(getterIndex >= 0);
        assertEquals(getterIndex, setterIndex);
    }

    /**
     * FT-002：getter 查询存在字段返回有效索引。
     */
    @Test
    void ft002_getterIndexForExistingFieldIsValid() {
        assertTrue(intFieldIndex >= 0);
    }

    /**
     * FT-003：setter 查询可写字段返回有效索引。
     */
    @Test
    void ft003_setterIndexForWritableFieldIsValid() {
        assertTrue(setterIndexOf(AllTypesFieldTestEntity.class, "intField") >= 0);
    }

    /**
     * FT-004：查询不存在字段，getter / setter 均返回 -1。
     */
    @Test
    void ft004_missingFieldReturnsMinusOne() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        assertEquals(-1, factory.getFieldGetterIndex("notExist"));
        assertEquals(-1, factory.getFieldSetterIndex("notExist"));
    }

    /**
     * FT-005：getter 严格查询不存在字段抛出 IllegalArgumentException，消息含 "Cannot get field"。
     */
    @Test
    void ft005_getterStrictLookupThrowsForMissingField() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> factory.getFieldGetterIndexOrThrow("notExist"));
        assertTrue(ex.getMessage().contains("Cannot get field"));
    }

    /**
     * FT-006：setter 严格查询不存在字段抛出 IllegalArgumentException，消息含 "Cannot set field"。
     */
    @Test
    void ft006_setterStrictLookupThrowsForMissingField() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> factory.getFieldSetterIndexOrThrow("notExist"));
        assertTrue(ex.getMessage().contains("Cannot set field"));
    }

    /**
     * FT-007：严格查询命中时与普通查询返回相同索引。
     */
    @Test
    void ft007_strictLookupMatchesNormalLookup() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        assertEquals(factory.getFieldGetterIndex("intField"),
                factory.getFieldGetterIndexOrThrow("intField"));
    }

    // ==================== 1.2 字段可见性采集 ====================

    /**
     * FT-008：当前类 public 字段可读可写（夹具 C）。
     */
    @Test
    void ft008_currentClassPublicFieldReadWrite() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(Child.class);
        Child child = new Child();
        int index = indexOf(Child.class, "publicField");

        assertEquals("child-public", invoker.get(index, child));
        invoker.set(index, child, "updated");
        assertEquals("updated", child.publicField);
    }

    /**
     * FT-009：当前类 protected 字段可读可写（以夹具 B 为目标类）。
     */
    @Test
    void ft009_currentClassProtectedFieldReadWrite() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(Parent.class);
        Parent parent = new Parent();
        int index = indexOf(Parent.class, "protectedField");

        assertEquals(10, invoker.getInt(index, parent));
        invoker.setInt(index, parent, 20);
        assertEquals(20, parent.protectedField);
    }

    /**
     * FT-010：当前类 default 字段可读可写（夹具 A）。
     */
    @Test
    void ft010_currentClassDefaultFieldReadWrite() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        assertEquals(0, invoker.getInt(intFieldIndex, entity));
        invoker.setInt(intFieldIndex, entity, 77);
        assertEquals(77, entity.intField);
    }

    /**
     * FT-011：当前类 private 字段可读可写（夹具 D）。
     */
    @Test
    void ft011_currentClassPrivateFieldReadWrite() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(PrivateEntity.class);
        PrivateEntity privateEntity = new PrivateEntity();
        int nameIndex = indexOf(PrivateEntity.class, "name");
        int ageIndex = indexOf(PrivateEntity.class, "age");

        invoker.set(nameIndex, privateEntity, "hello");
        invoker.setInt(ageIndex, privateEntity, 42);

        assertEquals("hello", invoker.get(nameIndex, privateEntity));
        assertEquals(42, invoker.getInt(ageIndex, privateEntity));
    }

    /**
     * FT-012：父类 public 字段可读可写（以夹具 C 为目标类）。
     */
    @Test
    void ft012_parentPublicFieldReadWrite() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(Child.class);
        Child child = new Child();
        int index = indexOf(Child.class, "publicOnly");

        assertEquals("parent-public-only", invoker.get(index, child));
        invoker.set(index, child, "updated");
        assertEquals("updated", child.publicOnly);
    }

    /**
     * FT-013：父类 protected 字段可读可写（以夹具 C 为目标类）。
     */
    @Test
    void ft013_parentProtectedFieldReadWrite() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(Child.class);
        Child child = new Child();
        int index = indexOf(Child.class, "protectedField");

        assertEquals(10, invoker.getInt(index, child));
        invoker.setInt(index, child, 11);
        assertEquals(11, child.protectedField);
    }

    /**
     * FT-014：父类 default 字段可读可写（以夹具 C 为目标类）。
     */
    @Test
    void ft014_parentDefaultFieldReadWrite() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(Child.class);
        Child child = new Child();
        int index = indexOf(Child.class, "defaultField");

        assertEquals("parent-default", invoker.get(index, child));
        invoker.set(index, child, "updated-default");
        assertEquals("updated-default", child.defaultField);
    }

    /**
     * FT-015：父类 private 字段不可读，getter 索引为 -1。
     */
    @Test
    void ft015_parentPrivateFieldGetterIndexIsMinusOne() {
        assertEquals(-1, indexOf(Child.class, "privateField"));
    }

    /**
     * FT-016：父类 private 字段不可写，setter 索引为 -1。
     */
    @Test
    void ft016_parentPrivateFieldSetterIndexIsMinusOne() {
        assertEquals(-1, setterIndexOf(Child.class, "privateField"));
    }

    /**
     * FT-017：父类 private 字段严格查询抛出 IllegalArgumentException。
     */
    @Test
    void ft017_parentPrivateFieldStrictLookupThrows() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(Child.class);
        assertThrows(IllegalArgumentException.class, () -> factory.getFieldGetterIndexOrThrow("privateField"));
    }

    /**
     * FT-018：同名字段读优先子类。
     */
    @Test
    void ft018_sameNameFieldReadPrefersChild() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(Child.class);
        Child child = new Child();
        int index = indexOf(Child.class, "publicField");
        assertEquals("child-public", invoker.get(index, child));
    }

    /**
     * FT-019：同名字段写只影响子类，父类同名字段不变。
     */
    @Test
    void ft019_sameNameFieldWriteOnlyAffectsChild() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(Child.class);
        Child child = new Child();
        int index = indexOf(Child.class, "publicField");

        invoker.set(index, child, "new-value");
        assertEquals("new-value", child.publicField);
        // 父类同名字段不受影响
        assertEquals("parent-public", ((Parent) child).publicField);
    }

    /**
     * FT-020：static 字段不进索引，getter / setter 均为 -1。
     */
    @Test
    void ft020_staticFieldExcluded() {
        assertEquals(-1, indexOf(ModifierEntity.class, "staticField"));
        assertEquals(-1, setterIndexOf(ModifierEntity.class, "staticField"));
    }

    /**
     * FT-021：transient 字段不进索引，getter / setter 均为 -1。
     */
    @Test
    void ft021_transientFieldExcluded() {
        assertEquals(-1, indexOf(ModifierEntity.class, "transientField"));
        assertEquals(-1, setterIndexOf(ModifierEntity.class, "transientField"));
    }

    /**
     * FT-022：synthetic 字段（this$0）不进索引，getter / setter 均为 -1。
     */
    @Test
    void ft022_syntheticFieldExcluded() {
        assertEquals(-1, indexOf(Outer.Inner.class, "this$0"));
        assertEquals(-1, setterIndexOf(Outer.Inner.class, "this$0"));
    }

    /**
     * FT-023：父类链字段整体可访问（childField / protectedField / defaultField / publicOnly）。
     */
    @Test
    void ft023_parentChainFieldsAllAccessible() {
        assertTrue(indexOf(Child.class, "childField") >= 0);
        assertTrue(indexOf(Child.class, "protectedField") >= 0);
        assertTrue(indexOf(Child.class, "defaultField") >= 0);
        assertTrue(indexOf(Child.class, "publicOnly") >= 0);
    }

    // ==================== 1.3 final 字段只读 ====================

    /**
     * FT-024：final 字段可读，返回初值 100（夹具 E）。
     */
    @Test
    void ft024_finalFieldReadable() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(FinalEntity.class);
        FinalEntity finalEntity = new FinalEntity();
        int index = indexOf(FinalEntity.class, "finalField");
        assertEquals(100, invoker.getInt(index, finalEntity));
    }

    /**
     * FT-025：final 字段 setter 索引为 -1。
     */
    @Test
    void ft025_finalFieldSetterIndexIsMinusOne() {
        assertEquals(-1, setterIndexOf(FinalEntity.class, "finalField"));
    }

    /**
     * FT-026：final 字段运行时写被拦截（字节码路径）。
     * <p>
     * 使用 getter 索引直接写入，字节码 setter 的 final 分支跳转 default，抛 IllegalArgumentException。
     */
    @Test
    void ft026_finalFieldRuntimeWriteBlocked() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(FinalEntity.class);
        FinalEntity finalEntity = new FinalEntity();
        int index = indexOf(FinalEntity.class, "finalField");
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(index, finalEntity, 200));
    }

    /**
     * FT-028：父类 final 字段可读不可写（以夹具 C 为目标类）。
     */
    @Test
    void ft028_parentFinalFieldReadableButNotWritable() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(Child.class);
        Child child = new Child();
        int index = indexOf(Child.class, "finalField");

        assertEquals(42, invoker.getInt(index, child));
        assertEquals(-1, setterIndexOf(Child.class, "finalField"));
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(index, child, 100));
    }

    // ==================== 1.4 基本类型专用 API 读写 ====================

    /**
     * FT-029：8 种基本类型专用 API 往返一致。
     */
    @Test
    void ft029_allPrimitiveTypesRoundTrip() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);

        invoker.setBoolean(booleanFieldIndex, entity, true);
        invoker.setByte(byteFieldIndex, entity, (byte) 9);
        invoker.setShort(shortFieldIndex, entity, (short) 300);
        invoker.setInt(intFieldIndex, entity, 123456);
        invoker.setLong(longFieldIndex, entity, 123456789L);
        invoker.setFloat(floatFieldIndex, entity, 3.14f);
        invoker.setDouble(doubleFieldIndex, entity, 2.71828);
        invoker.setChar(charFieldIndex, entity, 'Z');

        assertTrue(invoker.getBoolean(booleanFieldIndex, entity));
        assertEquals((byte) 9, invoker.getByte(byteFieldIndex, entity));
        assertEquals((short) 300, invoker.getShort(shortFieldIndex, entity));
        assertEquals(123456, invoker.getInt(intFieldIndex, entity));
        assertEquals(123456789L, invoker.getLong(longFieldIndex, entity));
        assertEquals(3.14f, invoker.getFloat(floatFieldIndex, entity), 0.0001f);
        assertEquals(2.71828, invoker.getDouble(doubleFieldIndex, entity), 0.000001);
        assertEquals('Z', invoker.getChar(charFieldIndex, entity));
    }

    /**
     * FT-030：Object 路径读写基本类型字段（装箱 / 拆箱）。
     */
    @Test
    void ft030_objectPathReadWritePrimitive() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        invoker.set(intFieldIndex, entity, 123);
        assertEquals(123, invoker.get(intFieldIndex, entity));
    }

    /**
     * FT-031：专用 API 与 Object API 混用同一字段，两次读取结果一致。
     */
    @Test
    void ft031_dedicatedAndObjectApiMixed() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);

        invoker.set(intFieldIndex, entity, 100);
        assertEquals(100, invoker.getInt(intFieldIndex, entity));

        invoker.setInt(intFieldIndex, entity, 200);
        assertEquals(200, invoker.get(intFieldIndex, entity));
    }

    /**
     * FT-032：全字段顺序写入后顺序读取，读回值与写入值一致。
     */
    @Test
    void ft032_allFieldsSequentialWriteThenRead() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);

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

    // ==================== 1.5 引用类型与装箱 ====================

    /**
     * FT-033：引用类型字段读写。
     */
    @Test
    void ft033_referenceFieldReadWrite() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        invoker.set(stringFieldIndex, entity, "reference");
        assertEquals("reference", invoker.get(stringFieldIndex, entity));
        assertEquals("reference", entity.stringField);
    }

    /**
     * FT-034：引用类型字段设 null 后可再写新值。
     */
    @Test
    void ft034_referenceFieldNullThenNewValue() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        invoker.set(stringFieldIndex, entity, null);
        assertNull(invoker.get(stringFieldIndex, entity));

        invoker.set(stringFieldIndex, entity, "new");
        assertEquals("new", invoker.get(stringFieldIndex, entity));
    }

    /**
     * FT-035：Integer 引用字段装箱值往返，读回类型为 Integer。
     */
    @Test
    void ft035_integerReferenceBoxingRoundTrip() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        invoker.set(integerFieldIndex, entity, 12345);
        Object value = invoker.get(integerFieldIndex, entity);
        assertEquals(12345, value);
        assertInstanceOf(Integer.class, value);
    }

    // ==================== 1.6 字段排序与索引分配 ====================

    /**
     * FT-036：字段按名称升序分配索引。
     */
    @Test
    void ft036_fieldsIndexedByNameAscending() {
        assertEquals(0, booleanFieldIndex);
        assertEquals(1, byteFieldIndex);
        assertEquals(2, charFieldIndex);
        assertEquals(3, doubleFieldIndex);
        assertEquals(4, floatFieldIndex);
        assertEquals(5, intFieldIndex);
        assertEquals(6, integerFieldIndex);
        assertEquals(7, longFieldIndex);
        assertEquals(8, shortFieldIndex);
        assertEquals(9, stringFieldIndex);
    }

    /**
     * FT-037：连续索引无空洞，索引集合恰为 {0..9}。
     */
    @Test
    void ft037_indicesAreContiguousWithoutGaps() {
        Set<Integer> indices = new HashSet<>();
        indices.add(indexOf(AllTypesFieldTestEntity.class, "booleanField"));
        indices.add(indexOf(AllTypesFieldTestEntity.class, "byteField"));
        indices.add(indexOf(AllTypesFieldTestEntity.class, "charField"));
        indices.add(indexOf(AllTypesFieldTestEntity.class, "doubleField"));
        indices.add(indexOf(AllTypesFieldTestEntity.class, "floatField"));
        indices.add(indexOf(AllTypesFieldTestEntity.class, "intField"));
        indices.add(indexOf(AllTypesFieldTestEntity.class, "integerField"));
        indices.add(indexOf(AllTypesFieldTestEntity.class, "longField"));
        indices.add(indexOf(AllTypesFieldTestEntity.class, "shortField"));
        indices.add(indexOf(AllTypesFieldTestEntity.class, "stringField"));

        Set<Integer> expected = new HashSet<>();
        for (int i = 0; i < 10; i++) {
            expected.add(i);
        }
        assertEquals(expected, indices);
    }

    /**
     * FT-038：索引稳定，多次查询同一字段返回相同索引。
     */
    @Test
    void ft038_indexLookupIsStable() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        int first = factory.getFieldGetterIndex("intField");
        for (int i = 0; i < 5; i++) {
            assertEquals(first, factory.getFieldGetterIndex("intField"));
        }
    }

    // ==================== 1.7 策略选择、缓存与空字段 ====================

    /**
     * FT-039：字段数 ≤ 500 走字节码策略，读写正常。
     */
    @Test
    void ft039_notMoreThan500FieldsUseByteCodeStrategy() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        assertNotNull(invoker);
        invoker.setInt(intFieldIndex, entity, 7);
        assertEquals(7, invoker.getInt(intFieldIndex, entity));
    }

    /**
     * FT-040：字段数 &gt; 500 时字节码策略放弃生成（of 返回 null），由工厂回退到 Handle 策略后读写正常。
     */
    @Test
    void ft040_moreThan500FieldsFallsBackToHandleStrategy() {
        // 夹具 I：Field1000Entity 字段数 1000 &gt; 500，字节码生成器返回失败，of 返回 null
        assertNull(FieldByteCodeInvoker.of(Field1000Entity.class));

        // 工厂入口自动回退到 VarHandle 策略，读写仍然可用
        FieldInvokerFactory factory = FieldInvokerFactory.of(Field1000Entity.class);
        assertNotNull(factory);
        Field1000Entity large = new Field1000Entity();
        int index = factory.getFieldGetterIndex("field1");
        factory.set(index, large, 999);
        assertEquals(999, factory.get(index, large));
    }

    /**
     * FT-041：字节码路径与 VarHandle 路径读写同一批字段结果一致。
     */
    @Test
    void ft041_byteCodeAndVarHandlePathsAgree() {
        FieldByteCodeInvoker byteCodeInvoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        FieldVarHandleInvoker varHandleInvoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        AllTypesFieldTestEntity a = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity b = new AllTypesFieldTestEntity();

        byteCodeInvoker.setInt(intFieldIndex, a, 123);
        varHandleInvoker.setInt(intFieldIndex, b, 123);
        byteCodeInvoker.set(stringFieldIndex, a, "same");
        varHandleInvoker.set(stringFieldIndex, b, "same");

        assertEquals(byteCodeInvoker.getInt(intFieldIndex, a), varHandleInvoker.getInt(intFieldIndex, b));
        assertEquals(byteCodeInvoker.get(stringFieldIndex, a), varHandleInvoker.get(stringFieldIndex, b));
    }

    /**
     * FT-042：工厂按目标类缓存，连续两次获取返回同一实例。
     */
    @Test
    void ft042_factoryCachesByTargetClass() {
        FieldInvokerFactory first = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        FieldInvokerFactory second = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        assertSame(first, second);
    }

    /**
     * FT-043：无可访问字段时字节码访问器无法生成，返回 null（夹具 H）。
     */
    @Test
    void ft043_emptyEntityYieldsNullInvoker() {
        assertNull(FieldByteCodeInvoker.of(EmptyEntity.class));
    }
}
