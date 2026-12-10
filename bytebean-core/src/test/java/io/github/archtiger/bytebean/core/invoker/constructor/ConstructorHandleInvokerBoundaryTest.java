package io.github.archtiger.bytebean.core.invoker.constructor;

import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * EB-001 ~ EB-018 的 MethodHandle 路径镜像文件。
 * 用例方法由 {@link AbstractConstructorInvokerBoundaryTest} 提供，本文件提供路径差异断言钩子。
 */
class ConstructorHandleInvokerBoundaryTest extends AbstractConstructorInvokerBoundaryTest {

    /**
     * 以 MethodHandle 实现构建本路径的基础 invoker。
     *
     * @param targetClass 目标类
     * @return 句柄路径 invoker
     */
    @Override
    protected ConstructorInvoker invokerFor(Class<?> targetClass) {
        return ConstructorHandleInvoker.of(targetClass);
    }

    /**
     * 非法索引断言：句柄路径同样抛 IllegalArgumentException，消息含索引值。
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
     * 引用类型不兼容断言：README 允许句柄路径包成 RuntimeException。
     *
     * @param invocation 触发调用的动作
     */
    @Override
    protected void assertTypeMismatchRejected(Executable invocation) {
        assertThrows(RuntimeException.class, invocation);
    }

    /**
     * 基本类型参数为 null 断言：README 允许句柄路径包成 RuntimeException。
     *
     * @param invocation 触发调用的动作
     */
    @Override
    protected void assertPrimitiveNullRejected(Executable invocation) {
        assertThrows(RuntimeException.class, invocation);
    }
}
