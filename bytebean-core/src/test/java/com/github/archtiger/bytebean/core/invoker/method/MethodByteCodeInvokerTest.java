package com.github.archtiger.bytebean.core.invoker.method;
import com.github.archtiger.bytebean.core.fixtures.method.TestMethodEntity;

import com.github.archtiger.bytebean.core.support.model.MethodGroup;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * {@link MethodByteCodeInvoker} 单元测试。
 * <p>
 * 直接验证字节码方法访问器：
 * <ul>
 *   <li>{@code of} 能为普通实体生成访问器；</li>
 *   <li>生成访问器与 {@link MethodGroup} 的方法索引保持一致；</li>
 *   <li>无参、单参和双参方法均可通过 Object 形式 invoke 调用；</li>
 *   <li>void 方法调用返回 null。</li>
 * </ul>
 */
class MethodByteCodeInvokerTest {

    /**
     * 查找方法在 MethodGroup 全局索引空间中的位置。
     */
    private static int methodIndex(MethodGroup group, String name, Class<?>... parameterTypes) {
        return group.methodAllList().stream()
                .filter(identify -> identify.access().method().getName().equals(name))
                .filter(identify -> java.util.Arrays.equals(identify.access().method().getParameterTypes(), parameterTypes))
                .findFirst()
                .map(MethodIdentify::index)
                .orElseThrow();
    }

    /**
     * 验证字节码访问器可以创建，并通过索引调用有返回值的方法。
     */
    @Test
    void generatedInvokerCallsMethods() {
        MethodByteCodeInvoker invoker = MethodByteCodeInvoker.of(TestMethodEntity.class);
        assertNotNull(invoker);
        TestMethodEntity entity = new TestMethodEntity();
        MethodGroup group = MethodGroup.of(TestMethodEntity.class);

        int setIntIndex = methodIndex(group, "setInt", int.class);
        invoker.invoke(setIntIndex, entity, 77);

        int getIntIndex = methodIndex(group, "getInt");
        assertEquals(77, invoker.invoke(getIntIndex, entity));

        int setStringIndex = methodIndex(group, "setString", String.class);
        invoker.invoke(setStringIndex, entity, "generated");

        int getStringIndex = methodIndex(group, "getString");
        assertEquals("generated", invoker.invoke(getStringIndex, entity));
    }

    /**
     * 验证 void 方法通过字节码访问器调用后返回 null。
     */
    @Test
    void generatedInvokerReturnsNullForVoidMethod() {
        MethodByteCodeInvoker invoker = MethodByteCodeInvoker.of(TestMethodEntity.class);
        assertNotNull(invoker);
        TestMethodEntity entity = new TestMethodEntity();
        MethodGroup group = MethodGroup.of(TestMethodEntity.class);

        int voidMethodIndex = methodIndex(group, "voidMethod");
        assertEquals(null, invoker.invoke(voidMethodIndex, entity));
    }
}
