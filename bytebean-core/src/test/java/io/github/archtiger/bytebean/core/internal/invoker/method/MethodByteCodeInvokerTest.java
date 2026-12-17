package io.github.archtiger.bytebean.core.internal.invoker.method;

import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import java.util.Objects;

/**
 * 字节码路径的完整功能测试（FT-001 ~ FT-059）。
 * <p>
 * 用例实现在 {@link MethodInvokerMirrorTests} 中，本类只提供字节码 invoker 工厂。
 */
class MethodByteCodeInvokerTest extends MethodInvokerMirrorTests {

    @Override
    protected RawMethodInvoker invoker(Class<?> declaringClass) {
        return Objects.requireNonNull(MethodByteCodeInvoker.of(declaringClass));
    }
}
