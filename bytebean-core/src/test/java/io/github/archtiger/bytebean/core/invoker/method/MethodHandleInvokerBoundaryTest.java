package io.github.archtiger.bytebean.core.invoker.method;

/**
 * MethodHandle 路径的极端边界测试（EB-001 ~ EB-047、EB-052 ~ EB-055）。
 * <p>
 * 用例实现在 {@link MethodInvokerBoundaryMirrorTests} 中，本类只提供 MethodHandle invoker 工厂。
 */
class MethodHandleInvokerBoundaryTest extends MethodInvokerBoundaryMirrorTests {

    @Override
    protected MethodInvoker invoker(Class<?> declaringClass) {
        return MethodHandleInvoker.of(declaringClass);
    }
}
