package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.method.DefaultMethodImplEntity;
import com.github.archtiger.bytebean.core.fixtures.method.RouteChildEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MethodAccessors} 单元测试。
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
class MethodAccessorsTest {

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
        MethodAccessors first = MethodAccessors.of(FactoryEntity.class);
        MethodAccessors second = MethodAccessors.of(FactoryEntity.class);

        assertNotNull(first);
        assertSame(first, second);
    }

    /**
     * 验证方法索引按方法名与参数类型精确匹配，不存在的方法返回 -1。
     */
    @Test
    void methodIndexLookupUsesNameAndParameterTypes() {
        MethodAccessors factory = MethodAccessors.of(FactoryEntity.class);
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
        MethodAccessors factory = MethodAccessors.of(FactoryEntity.class);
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
        MethodAccessors factory = MethodAccessors.of(FactoryEntity.class);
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

    /**
     * FT-043：父类 private / protected 方法经统一索引调用时命中正确声明类实现。
     */
    @Test
    void ft043ParentMethodsAreRoutedByDeclaringClass() {
        MethodAccessors factory = MethodAccessors.of(RouteChildEntity.class);
        assertNotNull(factory);
        RouteChildEntity entity = new RouteChildEntity();

        assertEquals("parent-private", factory.invoke(factory.getMethodIndexOrThrow("parentPrivate"), entity));
        assertEquals("parent-protected", factory.invoke(factory.getMethodIndexOrThrow("parentProtected"), entity));
    }

    /**
     * FT-044：接口默认方法经统一索引调用时按接口声明类路由。
     */
    @Test
    void ft044InterfaceDefaultMethodIsRoutedByDeclaringClass() {
        MethodAccessors factory = MethodAccessors.of(DefaultMethodImplEntity.class);
        assertNotNull(factory);

        int index = factory.getMethodIndexOrThrow("defaultMethod");
        assertEquals("default-method", factory.invoke(index, new DefaultMethodImplEntity()));
    }

    /**
     * EB-048：null / 空方法名查询返回 -1，不抛 NPE。
     */
    @Test
    void eb048NullAndEmptyMethodName() {
        MethodAccessors factory = MethodAccessors.of(FactoryEntity.class);
        assertNotNull(factory);
        assertEquals(-1, factory.getMethodIndex((String) null));
        assertEquals(-1, factory.getMethodIndex(""));
    }

    /**
     * EB-049：严格查询 null 方法名抛 IllegalArgumentException。
     */
    @Test
    void eb049StrictQueryNullMethodName() {
        MethodAccessors factory = MethodAccessors.of(FactoryEntity.class);
        assertNotNull(factory);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> factory.getMethodIndexOrThrow((String) null));
        assertTrue(error.getMessage().contains("Cannot find method null"));
    }

    /**
     * EB-050：参数类型数组为 null 时按不匹配处理。
     */
    @Test
    void eb050NullParameterTypeArray() {
        MethodAccessors factory = MethodAccessors.of(FactoryEntity.class);
        assertNotNull(factory);
        assertEquals(-1, factory.getMethodIndex("getValue", (Class<?>[]) null));
    }

    /**
     * EB-051：聚合层非法统一索引在路由前统一抛 IllegalArgumentException。
     */
    @Test
    void eb051IllegalUnifiedIndexIsRejectedBeforeRouting() {
        MethodAccessors factory = MethodAccessors.of(FactoryEntity.class);
        assertNotNull(factory);
        FactoryEntity entity = new FactoryEntity();

        IllegalArgumentException negative = assertThrows(IllegalArgumentException.class,
                () -> factory.invoke(-1, entity));
        assertTrue(negative.getMessage().contains("Invalid method index: -1"));

        IllegalArgumentException tooLarge = assertThrows(IllegalArgumentException.class,
                () -> factory.invoke(9999, entity));
        assertTrue(tooLarge.getMessage().contains("Invalid method index: 9999"));
    }
}
