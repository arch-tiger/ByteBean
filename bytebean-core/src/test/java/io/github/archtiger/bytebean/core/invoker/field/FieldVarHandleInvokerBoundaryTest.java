package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
/**
 * {@link FieldVarHandleInvoker} 极端边界测试（Handle 路径镜像文件）。
 * <p>
 * 承载 {@code FieldInvokerBoundaryMirrorTests} 中的 EB-001 ~ EB-057，仅提供 VarHandle 路径的 invoker 创建方式。
 */
class FieldVarHandleInvokerBoundaryTest extends FieldInvokerBoundaryMirrorTests {

    @Override
    protected FieldInvoker createInvoker(Class<?> targetClass) {
        return FieldVarHandleInvoker.of(targetClass).orElse(null);
    }
}
