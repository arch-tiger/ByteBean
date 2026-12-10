package io.github.archtiger.bytebean.core.invoker.field;

/**
 * {@link FieldByteCodeInvoker} 极端边界测试（字节码路径镜像文件）。
 * <p>
 * 承载 {@code FieldInvokerBoundaryMirrorTests} 中的 EB-001 ~ EB-056，仅提供字节码路径的 invoker 创建方式。
 */
class FieldByteCodeInvokerBoundaryTest extends FieldInvokerBoundaryMirrorTests {

    @Override
    protected FieldInvoker createInvoker(Class<?> targetClass) {
        return FieldByteCodeInvoker.of(targetClass);
    }
}
