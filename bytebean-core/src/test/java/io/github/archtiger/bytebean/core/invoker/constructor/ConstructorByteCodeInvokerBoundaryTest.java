package io.github.archtiger.bytebean.core.invoker.constructor;

import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * EB-001 ~ EB-018 的字节码路径镜像文件。
 * 用例方法由 {@link AbstractConstructorInvokerBoundaryTest} 提供，本文件提供路径差异断言钩子。
 */
class ConstructorByteCodeInvokerBoundaryTest extends AbstractConstructorInvokerBoundaryTest {

    /**
     * 以字节码实现构建本路径的基础 invoker。
     *
     * @param targetClass 目标类
     * @return 字节码路径 invoker
     */
    @Override
    protected ConstructorInvoker invokerFor(Class<?> targetClass) {
        return ConstructorByteCodeInvoker.of(targetClass);
    }

    /**
     * 非法索引断言：字节码路径统一抛 IllegalArgumentException，消息含索引值。
     *
     * @param index      非法索引
     * @param invocation 触发调用的动作
     */
    @Override
    protected void assertInvalidIndexRejected(int index, Executable invocation) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, invocation);
        assertEquals("Invalid constructor index: " + index, e.getMessage());
    }

    /**
     * 引用类型不兼容断言：字节码路径抛 ClassCastException。
     *
     * @param invocation 触发调用的动作
     */
    @Override
    protected void assertTypeMismatchRejected(Executable invocation) {
        assertThrows(ClassCastException.class, invocation);
    }

    /**
     * 基本类型参数为 null 断言：字节码路径抛 NullPointerException。
     *
     * @param invocation 触发调用的动作
     */
    @Override
    protected void assertPrimitiveNullRejected(Executable invocation) {
        assertThrows(NullPointerException.class, invocation);
    }
}
