package com.github.archtiger.bytebean.core.invoker.constructor;

import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link ConstructorByteCodeInvoker} 极端边界情况测试（字节码路径镜像文件）。
 * <p>
 * 依据 {@code docs/测试用例/ConstructorInvoker测试用例.md} 第二部分（用例编号 {@code EB-xxx}），
 * 承载 {@code EB-001 ~ EB-028}，用例方法由共用抽象基类
 * {@link AbstractConstructorInvokerBoundaryTest} 提供，本文件提供字节码路径的钩子实现。
 * <p>
 * 非法索引按公共约定 5 严格断言：抛 {@code IllegalArgumentException}，
 * 消息形如 {@code Invalid constructor index: <index>}（由生成的 tableswitch
 * default 分支经 {@code MessagePrefixes.throwIAEForConstructor} 抛出）。
 * 完整功能用例见 {@link ConstructorByteCodeInvokerTest}。
 */
class ConstructorByteCodeInvokerBoundaryTest extends AbstractConstructorInvokerBoundaryTest {

    /**
     * 字节码路径钩子：以 {@code ConstructorByteCodeInvoker.of} 构建基础 invoker。
     *
     * @param targetClass 目标类
     * @return 字节码路径基础 invoker
     */
    @Override
    protected ConstructorInvoker invokerFor(Class<?> targetClass) {
        return ConstructorByteCodeInvoker.of(targetClass);
    }

    /**
     * 字节码路径非法索引断言：按公共约定 5 严格校验异常类型与消息。
     * <p>
     * 生成的访问器对越界索引（tableswitch default 分支）抛
     * {@code IllegalArgumentException("Invalid constructor index: <index>")}。
     *
     * @param index      被传入的非法索引
     * @param invocation 触发非法调用的动作（JUnit Executable）
     */
    @Override
    protected void assertInvalidIndexRejected(int index, Executable invocation) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, invocation,
                "字节码路径非法索引应抛 IllegalArgumentException");
        assertEquals("Invalid constructor index: " + index, e.getMessage(),
                "异常消息应符合公共约定 5 的格式");
    }
}
