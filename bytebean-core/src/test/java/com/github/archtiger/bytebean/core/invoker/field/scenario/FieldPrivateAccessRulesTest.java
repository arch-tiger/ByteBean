package com.github.archtiger.bytebean.core.invoker.field.scenario;

import com.github.archtiger.bytebean.core.FieldAccessors;
import com.github.archtiger.bytebean.core.fixtures.field.PrivateFieldEntity;
import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * private 字段访问规则测试（领域功能测试）。
 * <p>
 * 验证字节码生成类作为目标类的 nestmate，可直接读写目标类的 private 字段；
 * 夹具 {@link PrivateFieldEntity} 复用 {@code fixtures.field} 共享包，不在测试类内联。
 * 行为规则由用例 FT-011 登记，本类从「重复创建访问器是否保持行为一致」的领域维度补充验证。
 */
class FieldPrivateAccessRulesTest {

    /**
     * 通过聚合工厂查询索引，字节码访问器可读写当前类 private 字段。
     * <p>
     * {@link PrivateFieldEntity} 无父类，统一索引与基础局部索引一致，
     * 因此这里可直接把工厂返回的索引传给基础访问器。
     */
    @Test
    void canReadAndWritePrivateFields() {
        final FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(PrivateFieldEntity.class)).value();
        assertNotNull(factory, "夹具 D 应存在可访问字段");
        final FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(PrivateFieldEntity.class);
        assertNotNull(invoker, "夹具 D 应能生成字节码访问器");
        final PrivateFieldEntity entity = new PrivateFieldEntity();

        final int nameIndex = factory.getFieldGetterIndex("name");
        final int ageIndex = factory.getFieldGetterIndex("age");

        invoker.set(nameIndex, entity, "hello");
        invoker.setInt(ageIndex, entity, 42);

        assertEquals("hello", invoker.get(nameIndex, entity), "private 引用字段应读到写入值");
        assertEquals(42, invoker.getInt(ageIndex, entity), "private 基本类型字段应读到写入值");
    }

    /**
     * 两次独立创建的字节码访问器行为一致：任一方写入，另一方都能读到同一份字段状态。
     * <p>
     * 这里只断言可观察的读写行为，不断言生成类是否复用或缓存命中，
     * 避免把实现细节固化为测试契约（缓存机制由工厂职责用例覆盖）。
     */
    @Test
    void repeatedByteCodeInvokersBehaveConsistently() {
        final FieldByteCodeInvoker first = FieldByteCodeInvoker.of(PrivateFieldEntity.class);
        final FieldByteCodeInvoker second = FieldByteCodeInvoker.of(PrivateFieldEntity.class);
        assertNotNull(first, "第一次创建应成功");
        assertNotNull(second, "第二次创建应成功");

        final FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(PrivateFieldEntity.class)).value();
        assertNotNull(factory, "夹具 D 应存在可访问字段");
        final int nameIndex = factory.getFieldGetterIndex("name");
        final int ageIndex = factory.getFieldGetterIndex("age");
        final PrivateFieldEntity entity = new PrivateFieldEntity();

        // 第一个访问器写入，第二个访问器读取
        first.set(nameIndex, entity, "first");
        first.setInt(ageIndex, entity, 1);
        assertEquals("first", second.get(nameIndex, entity), "第二个访问器应读到第一个访问器写入的引用值");
        assertEquals(1, second.getInt(ageIndex, entity), "第二个访问器应读到第一个访问器写入的基本类型值");

        // 第二个访问器写入，第一个访问器读取
        second.set(nameIndex, entity, "second");
        second.setInt(ageIndex, entity, 2);
        assertEquals("second", first.get(nameIndex, entity), "第一个访问器应读到第二个访问器写入的引用值");
        assertEquals(2, first.getInt(ageIndex, entity), "第一个访问器应读到第二个访问器写入的基本类型值");
    }
}
