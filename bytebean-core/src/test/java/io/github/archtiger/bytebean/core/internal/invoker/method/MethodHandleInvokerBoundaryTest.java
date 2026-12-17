package io.github.archtiger.bytebean.core.internal.invoker.method;

import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * MethodHandle 路径的极端边界测试（EB-001 ~ EB-047、EB-052 ~ EB-062）。
 * <p>
 * 用例实现在 {@link MethodInvokerBoundaryMirrorTests} 中，本类只提供 MethodHandle invoker 工厂与路径特有预期。
 */
class MethodHandleInvokerBoundaryTest extends MethodInvokerBoundaryMirrorTests {

    @Override
    protected RawMethodInvoker invoker(Class<?> declaringClass) {
        return MethodHandleInvoker.of(declaringClass);
    }

    /**
     * EB-056（句柄路径）：零参定长入口调用 1 参方法时，方法句柄类型不匹配转 IllegalArgumentException。
     */
    @Test
    void eb056ZeroArgEntryOnOneArgMethodThrowsIllegalArgument() {
        int index = localIndex(MethodEntity.class, "addInt", int.class);
        assertThrows(IllegalArgumentException.class,
                () -> invoker(MethodEntity.class).intInvoke(index, new MethodEntity()));
    }
}
