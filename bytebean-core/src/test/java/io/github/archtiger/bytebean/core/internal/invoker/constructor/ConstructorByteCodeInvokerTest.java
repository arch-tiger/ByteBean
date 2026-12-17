package io.github.archtiger.bytebean.core.internal.invoker.constructor;

import io.github.archtiger.bytebean.core.invoker.constructor.RawConstructorInvoker;
/**
 * FT-001 ~ FT-029、FT-030 的字节码路径镜像文件。
 * 用例方法由 {@link AbstractConstructorInvokerTest} 提供，本文件只提供字节码路径 invoker 钩子。
 */
class ConstructorByteCodeInvokerTest extends AbstractConstructorInvokerTest {

    /**
     * 以字节码实现构建本路径的基础 invoker。
     *
     * @param targetClass 目标类
     * @return 字节码路径 invoker；生成失败时返回 null
     */
    @Override
    protected RawConstructorInvoker invokerFor(Class<?> targetClass) {
        return ConstructorByteCodeInvoker.of(targetClass);
    }
}
