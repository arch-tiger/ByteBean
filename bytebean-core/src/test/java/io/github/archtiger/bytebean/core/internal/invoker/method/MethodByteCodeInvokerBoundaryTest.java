package io.github.archtiger.bytebean.core.internal.invoker.method;

import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 字节码路径的极端边界测试（EB-001 ~ EB-047、EB-052 ~ EB-062）。
 * <p>
 * 用例实现在 {@link MethodInvokerBoundaryMirrorTests} 中，本类只提供字节码 invoker 工厂与路径特有预期。
 */
class MethodByteCodeInvokerBoundaryTest extends MethodInvokerBoundaryMirrorTests {

    @Override
    protected RawMethodInvoker invoker(Class<?> declaringClass) {
        return Objects.requireNonNull(MethodByteCodeInvoker.of(declaringClass));
    }

    /**
     * EB-056（字节码路径）：零参定长入口调用 1 参方法时，生成方法读取空的参数数组，抛 ArrayIndexOutOfBoundsException。
     */
    @Test
    void eb056ZeroArgEntryOnOneArgMethodThrowsArrayIndexOutOfBounds() {
        int index = localIndex(MethodEntity.class, "addInt", int.class);
        assertThrows(ArrayIndexOutOfBoundsException.class,
                () -> invoker(MethodEntity.class).intInvoke(index, new MethodEntity()));
    }
}
