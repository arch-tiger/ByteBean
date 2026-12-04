package com.github.archtiger.bytebean.core.invoker.constructor;

import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ConstructorHandleInvoker} 极端边界情况测试（MethodHandle 路径镜像文件）。
 * <p>
 * 依据 {@code docs/测试用例/ConstructorInvoker测试用例.md} 第二部分（用例编号 {@code EB-xxx}），
 * 承载 {@code EB-001 ~ EB-028}，用例方法由共用抽象基类
 * {@link AbstractConstructorInvokerBoundaryTest} 提供，本文件提供 MethodHandle 路径的钩子实现。
 * <p>
 * <b>已知实现差异（用例文档附录 B 登记待对齐）：</b>当前 {@code ConstructorHandleInvoker.newInstance}
 * 直接以 {@code constructorHandles[index]} 取 Handle，非法索引由数组越界抛
 * {@code ArrayIndexOutOfBoundsException} 并被统一包装为 {@code RuntimeException}，
 * 异常类型与消息与字节码路径不一致；按附录 B「落地镜像边界测试时须以实测为准」，
 * 本文件非法索引按实测形态断言（顶层 RuntimeException、消息含索引值）。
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
     * MethodHandle 路径非法索引断言：按附录 B 实测口径断言
     * （顶层 {@code RuntimeException}，包装 {@code ArrayIndexOutOfBoundsException}，
     * 消息含索引值）。
     * <p>
     * 实测消息形如 {@code java.lang.ArrayIndexOutOfBoundsException: Index -1 out of bounds for length 18}；
     * 该形态与公共约定 5 的 {@code IllegalArgumentException} 不一致，属附录 B 登记的已知差异，
     * 待主代码对齐后应回到约定形态（届时同步收紧本断言）。
     *
     * @param index      被传入的非法索引
     * @param invocation 触发非法调用的动作（JUnit Executable）
     */
    @Override
    protected void assertInvalidIndexRejected(int index, Executable invocation) {
        RuntimeException e = assertThrows(RuntimeException.class, invocation,
                "MethodHandle 路径非法索引应被拦截（当前形态：RuntimeException 包装 ArrayIndexOutOfBoundsException）");
        assertNotNull(e.getMessage(), "异常消息应非空");
        assertTrue(e.getMessage().contains(String.valueOf(index)),
                "异常消息应包含索引值 " + index + "，实际：" + e.getMessage());
    }
}
