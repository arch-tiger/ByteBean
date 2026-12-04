package com.github.archtiger.bytebean.core.invoker.constructor;

import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link ConstructorHandleInvoker} 极端边界情况测试（MethodHandle 路径镜像文件）。
 * <p>
 * 依据 {@code docs/测试用例/ConstructorInvoker测试用例.md} 第二部分（用例编号 {@code EB-xxx}），
 * 承载 {@code EB-001 ~ EB-028}，用例方法由共用抽象基类
 * {@link AbstractConstructorInvokerBoundaryTest} 提供，本文件提供 MethodHandle 路径的钩子实现。
 * <p>
 * 非法索引已按公共约定 5 对齐：{@code ConstructorHandleInvoker.newInstance} 先做索引校验，
 * 抛 {@code IllegalArgumentException("Invalid constructor index: <index>")}，
 * 与字节码路径异常类型与消息一致，故本文件非法索引断言与字节码镜像文件相同。
 * 完整功能用例见 {@link ConstructorHandleInvokerTest}。
 */
class ConstructorHandleInvokerBoundaryTest extends AbstractConstructorInvokerBoundaryTest {

    /**
     * MethodHandle 路径钩子：以 {@code ConstructorHandleInvoker.of} 构建基础 invoker。
     *
     * @param targetClass 目标类
     * @return MethodHandle 路径基础 invoker
     */
    @Override
    protected ConstructorInvoker invokerFor(Class<?> targetClass) {
        return ConstructorHandleInvoker.of(targetClass);
    }

    /**
     * MethodHandle 路径非法索引断言：按公共约定 5 严格校验异常类型与消息。
     * <p>
     * 主代码已对齐：{@code newInstance} 入口先做索引边界校验，抛
     * {@code IllegalArgumentException("Invalid constructor index: <index>")}，
     * 与字节码路径一致（附录 B 原「实测形态差异」条目已标记为已修复）。
     *
     * @param index      被传入的非法索引
     * @param invocation 触发非法调用的动作（JUnit Executable）
     */
    @Override
    protected void assertInvalidIndexRejected(int index, Executable invocation) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, invocation,
                "MethodHandle 路径非法索引应抛 IllegalArgumentException");
        assertEquals("Invalid constructor index: " + index, e.getMessage(),
                "异常消息应符合公共约定 5 的格式");
    }
}
