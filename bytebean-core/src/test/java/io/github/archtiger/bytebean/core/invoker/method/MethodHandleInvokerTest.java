package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
/**
 * MethodHandle 路径的完整功能测试（FT-001 ~ FT-059）。
 * <p>
 * 用例实现在 {@link MethodInvokerMirrorTests} 中，本类只提供 MethodHandle invoker 工厂。
 */
class MethodHandleInvokerTest extends MethodInvokerMirrorTests {

    @Override
    protected MethodInvoker invoker(Class<?> declaringClass) {
        return MethodHandleInvoker.of(declaringClass).orElse(null);
    }
}
