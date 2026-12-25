package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
/**
 * FT-001 ~ FT-029、FT-030 的 MethodHandle 路径镜像文件。
 * 用例方法由 {@link AbstractConstructorInvokerTest} 提供，本文件只提供句柄路径 invoker 钩子。
 */
class ConstructorHandleInvokerTest extends AbstractConstructorInvokerTest {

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
}
