package com.github.archtiger.bytebean.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FieldInvokerFactory} 单元测试。
 * <p>
 * 覆盖工厂入口自身职责：
 * <ul>
 *   <li>按目标类缓存工厂实例；</li>
 *   <li>字段名到 getter / setter 索引的映射；</li>
 *   <li>final 字段可读但不可写；</li>
 *   <li>索引查询失败时返回 -1 或抛出 IllegalArgumentException；</li>
 *   <li>工厂作为 {@link com.github.archtiger.bytebean.core.invoker.field.FieldInvoker} 能完成读写。</li>
 * </ul>
 */
class FieldInvokerFactoryTest {

    /**
     * 字段夹具：包含可读写 private 字段、只读 final 字段与引用类型字段。
     */
    static class FactoryEntity {
        private int value;
        private String label;
        public final int version = 7;
    }

    /**
     * 验证相同目标类返回同一个缓存工厂实例。
     */
    @Test
    void ofCachesFactoryByTargetClass() {
        FieldInvokerFactory first = FieldInvokerFactory.of(FactoryEntity.class);
        FieldInvokerFactory second = FieldInvokerFactory.of(FactoryEntity.class);

        assertNotNull(first);
        assertSame(first, second);
    }

    /**
     * 验证 getter 索引查询：存在字段返回非负索引，不存在字段返回 -1，严格查询抛异常。
     */
    @Test
    void getterIndexLookupFollowsFieldName() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(FactoryEntity.class);
        assertNotNull(factory);

        int valueIndex = factory.getFieldGetterIndex("value");
        assertTrue(valueIndex >= 0);
        assertEquals(valueIndex, factory.getFieldGetterIndexOrThrow("value"));
        assertEquals(-1, factory.getFieldGetterIndex("missing"));
        assertThrows(IllegalArgumentException.class, () -> factory.getFieldGetterIndexOrThrow("missing"));
    }

    /**
     * 验证 setter 索引查询：普通字段可写，final 字段只读，不提供 setter 索引。
     */
    @Test
    void setterIndexLookupRejectsFinalField() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(FactoryEntity.class);
        assertNotNull(factory);

        assertTrue(factory.getFieldGetterIndex("version") >= 0);
        assertEquals(-1, factory.getFieldSetterIndex("version"));
        assertThrows(IllegalArgumentException.class, () -> factory.getFieldSetterIndexOrThrow("version"));

        int valueIndex = factory.getFieldSetterIndex("value");
        assertNotEquals(-1, valueIndex);
    }

    /**
     * 验证工厂转发的读写能力，以及 Object 形式读写基本类型字段时的装箱行为。
     */
    @Test
    void factoryDelegatesFieldReadAndWrite() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(FactoryEntity.class);
        assertNotNull(factory);
        FactoryEntity entity = new FactoryEntity();

        int valueIndex = factory.getFieldGetterIndexOrThrow("value");
        factory.set(valueIndex, entity, 42);
        assertEquals(42, factory.get(valueIndex, entity));

        int labelIndex = factory.getFieldGetterIndexOrThrow("label");
        factory.set(labelIndex, entity, "bytebean");
        assertEquals("bytebean", factory.get(labelIndex, entity));
    }
}
