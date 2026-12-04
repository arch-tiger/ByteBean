package com.github.archtiger.bytebean.core.invoker.field.scenario;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;

import com.github.archtiger.bytebean.core.FieldInvokerFactory;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 继承场景下的字段访问规则测试。
 * <p>
 * 验证 README 操作规则中「父类字段」相关条款：
 * <ul>
 *   <li>父类 public / protected / default 字段可读可写</li>
 *   <li>父类 private 字段不可读不可写</li>
 *   <li>子类与父类同名字段时，子类字段优先</li>
 *   <li>父类 final 字段可读但不可写</li>
 * </ul>
 * 同时验证 ByteCode 与 VarHandle 两条路径行为一致。
 */
class FieldInheritanceRulesTest {

    /**
     * 父类夹具，覆盖不同可见性与 final 字段的继承规则。
     */
    static class Parent {
        public String publicField = "parent-public";
        protected int protectedField = 10;
        String defaultField = "parent-default";
        private String privateField = "parent-private";
        public final int finalField = 42;

        public String getPrivateField() {
            return privateField;
        }
    }

    /**
     * 子类夹具，覆盖当前类私有字段与父类同名字段的遮蔽规则。
     */
    static class Child extends Parent {
        private String childField = "child";
        // 与父类同名字段，子类声明应优先
        public String publicField = "child-public";
    }

    @Test
    void testParentFieldsEnterIndex() {
        List<String> names = ByteBeanMemberResolver.resolveFields(Child.class).stream()
                .map(access -> access.field().getName())
                .collect(Collectors.toList());

        assertTrue(names.contains("childField"));
        assertTrue(names.contains("protectedField"));
        assertTrue(names.contains("defaultField"));
        assertTrue(names.contains("finalField"));
        // 父类 private 不进入索引
        assertFalse(names.contains("privateField"));
    }

    @Test
    void testParentPublicAndProtectedFieldsReadableWritable() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(Child.class);
        assertNotNull(factory);
        Child child = new Child();

        int publicIndex = factory.getFieldGetterIndexOrThrow("publicField");
        int protectedIndex = factory.getFieldGetterIndexOrThrow("protectedField");
        int defaultIndex = factory.getFieldGetterIndexOrThrow("defaultField");

        assertEquals("child-public", factory.get(publicIndex, child));
        assertEquals(10, factory.getInt(protectedIndex, child));
        assertEquals("parent-default", factory.get(defaultIndex, child));

        factory.set(publicIndex, child, "updated-public");
        factory.setInt(protectedIndex, child, 20);
        factory.set(defaultIndex, child, "updated-default");

        assertEquals("updated-public", child.publicField);
        assertEquals(20, child.protectedField);
        assertEquals("updated-default", child.defaultField);
    }

    @Test
    void testParentPrivateFieldNotAccessible() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(Child.class);
        assertNotNull(factory);

        assertEquals(ExceptionCode.INVALID_INDEX, factory.getFieldGetterIndex("privateField"));
        assertEquals(ExceptionCode.INVALID_INDEX, factory.getFieldSetterIndex("privateField"));
        assertThrows(IllegalArgumentException.class, () -> factory.getFieldGetterIndexOrThrow("privateField"));
    }

    @Test
    void testChildFieldShadowsParentField() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(Child.class);
        assertNotNull(factory);
        Child child = new Child();

        int index = factory.getFieldGetterIndexOrThrow("publicField");
        // 子类字段优先，读取的是子类声明的字段
        assertEquals("child-public", factory.get(index, child));

        factory.set(index, child, "new-value");
        assertEquals("new-value", child.publicField);
        assertEquals("parent-public", ((Parent) child).publicField);
    }

    @Test
    void testParentFinalFieldReadableButNotWritable() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(Child.class);
        assertNotNull(factory);
        Child child = new Child();

        int index = factory.getFieldGetterIndexOrThrow("finalField");
        assertEquals(42, factory.getInt(index, child));

        assertEquals(ExceptionCode.INVALID_INDEX, factory.getFieldSetterIndex("finalField"));
        assertThrows(IllegalArgumentException.class, () -> factory.setInt(index, child, 100));
    }

    @Test
    void testVarHandlePathMatchesByteCodePath() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(Child.class);
        FieldInvokerFactory factory = FieldInvokerFactory.of(Child.class);
        assertNotNull(factory);
        Child child = new Child();

        int publicIndex = factory.getFieldGetterIndexOrThrow("publicField");
        int protectedIndex = factory.getFieldGetterIndexOrThrow("protectedField");
        assertEquals("child-public", invoker.get(publicIndex, child));
        assertEquals(10, invoker.getInt(protectedIndex, child));

        invoker.set(publicIndex, child, "via-varhandle");
        assertEquals("via-varhandle", child.publicField);

        int finalIndex = factory.getFieldGetterIndexOrThrow("finalField");
        assertEquals(42, invoker.getInt(finalIndex, child));
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(finalIndex, child, 100));
    }
}
