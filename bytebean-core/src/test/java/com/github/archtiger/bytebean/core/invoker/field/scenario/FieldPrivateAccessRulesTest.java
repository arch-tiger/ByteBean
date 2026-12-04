package com.github.archtiger.bytebean.core.invoker.field.scenario;

import com.github.archtiger.bytebean.core.FieldInvokerFactory;
import com.github.archtiger.bytebean.core.bytecode.field.FieldByteCodeInvokerGenerator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * 验证 FieldInvoker 能够读写目标类的 private 字段。
 */
class FieldPrivateAccessRulesTest {

    @Test
    void canReadAndWritePrivateFields() {
        FieldInvokerFactory factory = FieldInvokerFactory.of(PrivateEntity.class);
        PrivateEntity entity = new PrivateEntity();

        int nameIndex = factory.getFieldGetterIndexOrThrow("name");
        int ageIndex = factory.getFieldGetterIndexOrThrow("age");

        factory.set(nameIndex, entity, "hello");
        factory.setInt(ageIndex, entity, 42);

        assertEquals("hello", factory.get(nameIndex, entity));
        assertEquals(42, factory.getInt(ageIndex, entity));
    }

    @Test
    void generatesHiddenClassOnlyOncePerTargetClass() {
        assertSame(
                FieldByteCodeInvokerGenerator.generateClass(PrivateEntity.class).invokerClass(),
                FieldByteCodeInvokerGenerator.generateClass(PrivateEntity.class).invokerClass()
        );
    }

    /**
     * 当前类私有字段夹具，用于验证 NESTMATE 私有字段访问能力。
     */
    static class PrivateEntity {
        private String name;
        private int age;
    }
}
