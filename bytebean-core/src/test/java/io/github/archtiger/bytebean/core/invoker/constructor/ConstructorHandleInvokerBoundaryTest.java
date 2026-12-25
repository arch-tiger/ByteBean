package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * EB-001 ~ EB-018、EB-036、EB-037 的 MethodHandle 路径镜像文件。
 * 用例方法由 {@link AbstractConstructorInvokerBoundaryTest} 提供；0.6.0 起两条路径的异常口径一致，
 * 本文件只提供本路径的 invoker 构建方式与非法索引断言。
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
        return ConstructorHandleInvoker.of(targetClass).orElse(null);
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
}
