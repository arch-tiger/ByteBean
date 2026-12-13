package io.github.archtiger.bytebean.core.invoker.method;

import java.util.Objects;

/**
 * 字节码路径的极端边界测试（EB-001 ~ EB-047、EB-052 ~ EB-054）。
 * <p>
 * 用例实现在 {@link MethodInvokerBoundaryMirrorTests} 中，本类只提供字节码 invoker 工厂。
 */
class MethodByteCodeInvokerBoundaryTest extends MethodInvokerBoundaryMirrorTests {

    @Override
    protected MethodInvoker invoker(Class<?> declaringClass) {
        return Objects.requireNonNull(MethodByteCodeInvoker.of(declaringClass));
    }
}
