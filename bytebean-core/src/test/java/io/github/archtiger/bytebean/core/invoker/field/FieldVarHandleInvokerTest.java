package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
/**
 * {@link FieldVarHandleInvoker} 完整功能测试（Handle 路径镜像文件）。
 * <p>
 * 承载 {@code FieldInvokerMirrorTests} 中的 FT-001 ~ FT-049，仅提供 VarHandle 路径的 invoker 创建方式。
 * 极端边界用例见 {@link FieldVarHandleInvokerBoundaryTest}。
 */
class FieldVarHandleInvokerTest extends FieldInvokerMirrorTests {

    @Override
    protected FieldInvoker createInvoker(Class<?> targetClass) {
        return FieldVarHandleInvoker.of(targetClass).orElse(null);
    }
}
