package com.github.archtiger.bytebean.core.invoker.constructor;

/**
 * {@link ConstructorHandleInvoker} 完整功能测试（MethodHandle 路径镜像文件）。
 * <p>
 * 依据 {@code docs/core/测试用例/ConstructorInvoker测试用例.md} 第一部分，
 * 承载 {@code FT-001 ~ FT-016}、{@code FT-019 ~ FT-024}、{@code FT-029}；
 * 用例方法由 {@link AbstractConstructorInvokerTest} 提供，本文件提供 MethodHandle 路径 invoker 钩子。
 * 极端边界用例见 {@link ConstructorHandleInvokerBoundaryTest}。
 */
class ConstructorHandleInvokerTest extends AbstractConstructorInvokerTest {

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
}
