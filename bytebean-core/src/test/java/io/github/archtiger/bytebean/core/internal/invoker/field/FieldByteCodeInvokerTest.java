package io.github.archtiger.bytebean.core.internal.invoker.field;

import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
/**
 * {@link FieldByteCodeInvoker} 完整功能测试（字节码路径镜像文件）。
 * <p>
 * 承载 {@code FieldInvokerMirrorTests} 中的 FT-001 ~ FT-049，仅提供字节码路径的 invoker 创建方式。
 * 极端边界用例见 {@link FieldByteCodeInvokerBoundaryTest}。
 */
class FieldByteCodeInvokerTest extends FieldInvokerMirrorTests {

    @Override
    protected RawFieldInvoker createInvoker(Class<?> targetClass) {
        return FieldByteCodeInvoker.of(targetClass);
    }
}
