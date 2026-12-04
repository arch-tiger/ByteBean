package com.github.archtiger.bytebean.core;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MethodInvokerFactory} 单元测试。
 * <p>
 * 覆盖工厂入口自身职责：
 * <ul>
 *   <li>按目标类缓存工厂实例；</li>
 *   <li>方法名 + 参数类型到方法索引的映射；</li>
 *   <li>支持通过 {@link Method} 对象查询索引；</li>
 *   <li>索引查询失败时返回 -1 或抛出 IllegalArgumentException；</li>
 *   <li>工厂作为 {@link com.github.archtiger.bytebean.core.invoker.method.MethodInvoker} 能完成方法调用。</li>
 * </ul>
 */
class MethodInvokerFactoryTest {

    /**
     * 方法夹具：包含实例方法、重载方法、私有方法和静态方法。
     */
    static class FactoryEntity {
        private int value;

        public int getValue() {
            return value;
        }

        public void setValue(int value) {
            this.value = value;
        }

        public int add(int a, int b) {
            return a + b;
        }

        public void noOp() {
        }

        private void hidden() {
        }

        public static void staticMethod() {
        }
    }

    /**
     * 验证相同目标类返回同一个缓存工厂实例。
     */
    @Test
    void ofCachesFactoryByTargetClass() {
        MethodInvokerFactory first = MethodInvokerFactory.of(FactoryEntity.class);
        MethodInvokerFactory second = MethodInvokerFactory.of(FactoryEntity.class);

        assertNotNull(first);
        assertSame(first, second);
    }

    /**
     * 验证方法索引按方法名与参数类型精确匹配，不存在的方法返回 -1。
     */
    @Test
    void methodIndexLookupUsesNameAndParameterTypes() {
        MethodInvokerFactory factory = MethodInvokerFactory.of(FactoryEntity.class);
        assertNotNull(factory);

        int addIndex = factory.getMethodIndex("add", int.class, int.class);
        assertTrue(addIndex >= 0);
        assertEquals(addIndex, factory.getMethodIndexOrThrow("add", int.class, int.class));
        assertEquals(-1, factory.getMethodIndex("add", Integer.class, Integer.class));
        assertEquals(-1, factory.getMethodIndex("missing"));
        assertThrows(IllegalArgumentException.class, () -> factory.getMethodIndexOrThrow("missing"));
    }

    /**
     * 验证通过反射 Method 对象也能查询到对应索引。
     */
    @Test
    void methodIndexLookupAcceptsReflectMethod() throws Exception {
        MethodInvokerFactory factory = MethodInvokerFactory.of(FactoryEntity.class);
        assertNotNull(factory);

        Method method = FactoryEntity.class.getMethod("getValue");
        int index = factory.getMethodIndex(method);

        assertTrue(index >= 0);
        assertEquals(index, factory.getMethodIndex("getValue"));
    }

    /**
     * 验证工厂转发的方法调用能力，包括无参、双参和 void 方法。
     */
    @Test
    void factoryDelegatesMethodInvocation() {
        MethodInvokerFactory factory = MethodInvokerFactory.of(FactoryEntity.class);
        assertNotNull(factory);
        FactoryEntity entity = new FactoryEntity();

        int setValueIndex = factory.getMethodIndexOrThrow("setValue", int.class);
        factory.invoke(setValueIndex, entity, 11);
        int getValueIndex = factory.getMethodIndexOrThrow("getValue");
        assertEquals(11, factory.invoke(getValueIndex, entity));

        int addIndex = factory.getMethodIndexOrThrow("add", int.class, int.class);
        assertEquals(5, factory.invoke(addIndex, entity, 2, 3));

        int noOpIndex = factory.getMethodIndexOrThrow("noOp");
        assertEquals(null, factory.invoke(noOpIndex, entity));
    }
}
