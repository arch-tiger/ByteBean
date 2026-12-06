package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import com.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import com.github.archtiger.bytebean.core.fixtures.field.EmptyFieldEntity;
import com.github.archtiger.bytebean.core.fixtures.field.FinalFieldEntity;
import com.github.archtiger.bytebean.core.fixtures.field.LargeFieldsEntity;
import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FieldAccessors} 聚合层完整功能测试（FT-001 ~ FT-014）。
 * <p>
 * 依据 {@code ../../../../docs/core/测试用例/FieldAccessors测试用例.md}，本文件承载聚合层自身职责：
 * 工厂创建、策略选择与回退、缓存、索引查询、统一索引读写（继承链路由）、
 * 特化 API 路由、两条策略路径等价性。
 * <p>
 * 基础 {@link com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker} /
 * {@link com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker} 的完整功能测试
 * 由 {@code FieldByteCodeInvokerTest} / {@code FieldVarHandleInvokerTest} 承载，两者互不重叠。
 */
class FieldAccessorsTest {

    // ==================== FT-001 ~ FT-002：工厂创建与空实体 ====================

    /**
     * FT-001：of() 对含可访问字段的类返回非 null。
     * <p>
     * 夹具 A（AllTypesFieldTestEntity）声明 10 个实例字段，全部进入索引。
     */
    @Test
    void ft001_ofReturnsNonNullForEntityWithFields() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        assertNotNull(accessors, "含可访问字段的类应返回非 null 访问器");
    }

    /**
     * FT-002：of() 对无可访问字段类返回 null。
     * <p>
     * 夹具 EmptyFieldEntity 仅含 static 字段（不进入索引），无实例字段可访问。
     */
    @Test
    void ft002_ofReturnsNullForEntityWithoutFields() {
        assertNull(FieldAccessors.of(EmptyFieldEntity.class).value(),
                "无可访问实例字段时应返回 null");
    }

    // ==================== FT-003：缓存 ====================

    /**
     * FT-003：of() 按目标类缓存（同一 Class 两次 of 返回同一实例）。
     */
    @Test
    void ft003_ofCachesByTargetClass() {
        FieldAccessors first = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        FieldAccessors second = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        assertNotNull(first);
        assertSame(first, second, "同一目标类应命中缓存返回同一实例");
    }

    // ==================== FT-004 ~ FT-005：策略选择与回退 ====================

    /**
     * FT-004：字段数 ≤ 465 优先字节码策略。
     * <p>
     * 夹具 A 字段数 10 ≤ 465，验证字节码 invoker 生成成功、经聚合层读写正常。
     */
    @Test
    void ft004_le465FieldsPrefersByteCodeStrategy() {
        FieldByteCodeInvoker byteCodeInvoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        assertNotNull(byteCodeInvoker, "字段数 ≤ 465 时字节码 invoker 应可用");

        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        int intFieldIndex = accessors.getFieldGetterIndex("intField");
        accessors.setInt(intFieldIndex, entity, 42);
        assertEquals(42, accessors.getInt(intFieldIndex, entity), "经聚合层读写 intField 应正常");
    }

    /**
     * FT-005：字段数 > 465 自动回退 VarHandle。
     * <p>
     * 夹具 LargeFieldsEntity 字段数 1000 > 465，验证字节码策略返回 null、聚合层自动回退且读写正常。
     */
    @Test
    void ft005_gt465FieldsFallsBackToVarHandleStrategy() {
        assertNull(FieldByteCodeInvoker.of(LargeFieldsEntity.class),
                "字段数 > 465 时字节码 invoker 应返回 null");

        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(LargeFieldsEntity.class)).value();
        assertNotNull(accessors, "聚合层应自动回退 VarHandle 且返回有效实例");
        LargeFieldsEntity large = new LargeFieldsEntity();
        int index = accessors.getFieldGetterIndex("field1");
        accessors.set(index, large, 999);
        assertEquals(999, accessors.get(index, large), "回退后经聚合层读写 field1 应正常");
    }

    // ==================== FT-006 ~ FT-009：索引查询 ====================

    /**
     * FT-006：getFieldGetterIndex 按字段名精确匹配存在的字段。
     */
    @Test
    void ft006_getFieldGetterIndexMatchesExistingField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        int intFieldIndex = accessors.getFieldGetterIndex("intField");
        assertTrue(intFieldIndex >= 0, "存在的字段应返回有效索引，实际 " + intFieldIndex);

        // 索引可用于读取（初始值为 0）
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        assertEquals(0, accessors.getInt(intFieldIndex, entity));
    }

    /**
     * FT-007：getFieldGetterIndex 对不存在字段返回 -1。
     */
    @Test
    void ft007_getFieldGetterIndexReturnsMinusOneForMissingField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        assertEquals(-1, accessors.getFieldGetterIndex("nonExistentField"),
                "不存在的字段应返回 -1");
    }

    /**
     * FT-008：getFieldSetterIndex 对 final 字段返回 -1（不可写）。
     * <p>
     * 夹具 FinalFieldEntity 含 final int 字段 finalField — getter 索引有效，setter 索引为 -1。
     */
    @Test
    void ft008_getFieldSetterIndexReturnsMinusOneForFinalField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(FinalFieldEntity.class)).value();
        int getterIndex = accessors.getFieldGetterIndex("finalField");
        int setterIndex = accessors.getFieldSetterIndex("finalField");
        assertTrue(getterIndex >= 0, "final 字段的 getter 索引应有效（可读）");
        assertEquals(-1, setterIndex, "final 字段的 setter 索引应为 -1（不可写）");

        // final 字段 getter 索引可以读得初值 100
        FinalFieldEntity entity = new FinalFieldEntity();
        assertEquals(100, accessors.getInt(getterIndex, entity),
                "final 字段应能经 getter 索引读得初值");
    }

    /**
     * FT-009：getFieldSetterIndex 对可写字段返回 ≥ 0。
     */
    @Test
    void ft009_getFieldSetterIndexReturnsValidForWritableField() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        int intFieldSetterIndex = accessors.getFieldSetterIndex("intField");
        assertTrue(intFieldSetterIndex >= 0, "可写字段应返回有效 setter 索引");

        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        accessors.setInt(intFieldSetterIndex, entity, 777);
        assertEquals(777, accessors.getInt(accessors.getFieldGetterIndex("intField"), entity),
                "经 setter 写入后 getter 读回值应正确");
    }

    // ==================== FT-010 ~ FT-011：统一索引继承链路由 ====================

    /**
     * FT-010：统一索引读取子类 private 字段（基础路由）。
     * <p>
     * 夹具 ChildEntity extends ParentEntity，子类声明 childField（private String）。
     * 聚合层通过统一索引 + 声明类路由，无需反射突破可见性即可读取。
     */
    @Test
    void ft010_readChildPrivateFieldViaUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class)).value();
        int childFieldIndex = accessors.getFieldGetterIndex("childField");
        assertTrue(childFieldIndex >= 0, "子类 private 字段应进入索引");

        ChildEntity entity = new ChildEntity();
        assertEquals("child", accessors.get(childFieldIndex, entity),
                "子类 private 字段应能经聚合层正常读取");
    }

    /**
     * FT-011：统一索引读取父类字段（索引转换 + 按声明类路由）。
     * <p>
     * 夹具 ChildEntity extends ParentEntity，父类含 protectedField、defaultField、privateField、
     * publicOnly（不受遮蔽）。子类声明了同名字段 publicField 遮蔽父类对应字段；
     * 统一索引里父类 publicField 被过滤，但父类基础 invoker 仍按自身完整字段表编号。
     * <p>
     * 历史问题：聚合层用统一列表的游标推算局部索引，父类 publicField 被遮蔽后，
     * 其后的 publicOnly 少算一位，实际命中 publicField。
     * 当前修法：FieldAccessors 按 declaringClass 重建与基础 invoker 同源的局部索引表，
     * 显式查表得到 publicOnly 的真实局部索引 6，不再依赖游标。
     */
    @Test
    void ft011_readParentFieldsViaUnifiedIndexWithDeclarationClassRouting() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class)).value();
        ChildEntity entity = new ChildEntity();

        // 父类 protected 字段
        int protectedIndex = accessors.getFieldGetterIndex("protectedField");
        assertEquals(10, accessors.getInt(protectedIndex, entity));

        // 父类包私有字段（跨包只能经 invoker 访问）
        int defaultIndex = accessors.getFieldGetterIndex("defaultField");
        assertEquals("parent-default", accessors.get(defaultIndex, entity));

        // 父类 private 字段 — 核心验证点：路由到父类基础 invoker
        int privateIndex = accessors.getFieldGetterIndex("privateField");
        assertEquals("parent-private", accessors.get(privateIndex, entity));

        // 父类 transient 字段（按普通字段处理）
        int transientIndex = accessors.getFieldGetterIndex("parentTransientField");
        assertNull(accessors.get(transientIndex, entity));

        // 父类 public 字段（不受子类遮蔽，验证局部索引按声明类自身字段表查表）
        // 历史上游标法把 publicOnly 算成局部 5，命中被遮蔽的 publicField，读回 "parent-public"；
        // 修后查表得到 6，正确命中 publicOnly，读回 "parent-public-only"
        int publicOnlyIndex = accessors.getFieldGetterIndex("publicOnly");
        assertEquals("parent-public-only", accessors.get(publicOnlyIndex, entity),
                "不受遮蔽的父类 public 字段应正确命中 publicOnly 而非被遮蔽的 publicField");
    }

    // ==================== FT-012 ~ FT-013：统一索引写入 + 特化 API ====================

    /**
     * FT-012：统一索引写入子类字段后读回正确。
     */
    @Test
    void ft012_writeThenReadWritableFieldViaUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        int setterIndex = accessors.getFieldSetterIndex("stringField");
        accessors.set(setterIndex, entity, "hello-bytebean");

        int getterIndex = accessors.getFieldGetterIndex("stringField");
        assertEquals("hello-bytebean", accessors.get(getterIndex, entity));
    }

    /**
     * FT-013：特化 API（8 种 primitive + Object）经统一索引路由读写正确。
     * <p>
     * 聚合层的 setX/getX 特化入口同样要先做统一索引 → 局部索引转换再转发，
     * 本用例逐一验证 8 种 primitive 字段 + Object 字段的特化入口。
     */
    @Test
    void ft013_specializedApisRouteCorrectlyThroughUnifiedIndex() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        // byte
        int byteIdx = accessors.getFieldSetterIndex("byteField");
        accessors.setByte(byteIdx, entity, (byte) 127);
        assertEquals((byte) 127, accessors.getByte(accessors.getFieldGetterIndex("byteField"), entity));

        // short
        int shortIdx = accessors.getFieldSetterIndex("shortField");
        accessors.setShort(shortIdx, entity, (short) 32767);
        assertEquals((short) 32767, accessors.getShort(accessors.getFieldGetterIndex("shortField"), entity));

        // int
        int intIdx = accessors.getFieldSetterIndex("intField");
        accessors.setInt(intIdx, entity, 2147483647);
        assertEquals(2147483647, accessors.getInt(accessors.getFieldGetterIndex("intField"), entity));

        // long
        int longIdx = accessors.getFieldSetterIndex("longField");
        accessors.setLong(longIdx, entity, 9999999999L);
        assertEquals(9999999999L, accessors.getLong(accessors.getFieldGetterIndex("longField"), entity));

        // float
        int floatIdx = accessors.getFieldSetterIndex("floatField");
        accessors.setFloat(floatIdx, entity, 3.14f);
        assertEquals(3.14f, accessors.getFloat(accessors.getFieldGetterIndex("floatField"), entity), 0.0001f);

        // double
        int doubleIdx = accessors.getFieldSetterIndex("doubleField");
        accessors.setDouble(doubleIdx, entity, 2.718281828);
        assertEquals(2.718281828, accessors.getDouble(accessors.getFieldGetterIndex("doubleField"), entity), 0.000001);

        // boolean
        int booleanIdx = accessors.getFieldSetterIndex("booleanField");
        accessors.setBoolean(booleanIdx, entity, true);
        assertTrue(accessors.getBoolean(accessors.getFieldGetterIndex("booleanField"), entity));

        // char
        int charIdx = accessors.getFieldSetterIndex("charField");
        accessors.setChar(charIdx, entity, 'Z');
        assertEquals('Z', accessors.getChar(accessors.getFieldGetterIndex("charField"), entity));

        // Object（通用 set / get）
        int strIdx = accessors.getFieldSetterIndex("stringField");
        accessors.set(strIdx, entity, "specialized-works");
        assertEquals("specialized-works", accessors.get(accessors.getFieldGetterIndex("stringField"), entity));
    }

    // ==================== FT-014：两条策略路径等价性 ====================

    /**
     * FT-014：两条策略路径（ByteCode / VarHandle）经统一索引读写同一批字段，读回值一致。
     * <p>
     * 分别用 {@link FieldByteCodeInvoker}、{@link FieldVarHandleInvoker}、聚合层 {@link FieldAccessors}
     * 写入同名字段后读回，三者值完全一致 — 同一份 resolver 计算字段清单，索引空间相同。
     */
    @Test
    void ft014_bothStrategyPathsProduceEquivalentResults() {
        FieldByteCodeInvoker byteCodeInvoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        FieldVarHandleInvoker varHandleInvoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        assertNotNull(byteCodeInvoker);
        assertNotNull(varHandleInvoker);

        // 聚合层统一索引
        int intIdx = accessors.getFieldGetterIndex("intField");
        int strIdx = accessors.getFieldGetterIndex("stringField");

        AllTypesFieldTestEntity a = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity b = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity c = new AllTypesFieldTestEntity();

        // 三条路径分别写入
        byteCodeInvoker.setInt(intIdx, a, 111);
        varHandleInvoker.setInt(intIdx, b, 111);
        accessors.setInt(intIdx, c, 111);

        byteCodeInvoker.set(strIdx, a, "abc");
        varHandleInvoker.set(strIdx, b, "abc");
        accessors.set(strIdx, c, "abc");

        // 三条路径读回值一致（索引空间相同，所以局部索引也相同）
        assertEquals(byteCodeInvoker.getInt(intIdx, a), varHandleInvoker.getInt(intIdx, b));
        assertEquals(byteCodeInvoker.getInt(intIdx, a), accessors.getInt(intIdx, c));
        assertEquals(byteCodeInvoker.get(strIdx, a), varHandleInvoker.get(strIdx, b));
        assertEquals(byteCodeInvoker.get(strIdx, a), accessors.get(strIdx, c));
    }
}
