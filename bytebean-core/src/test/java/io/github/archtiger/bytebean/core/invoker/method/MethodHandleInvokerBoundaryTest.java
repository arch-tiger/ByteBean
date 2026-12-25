package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SingleArityMethodsEntity;
import io.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import org.junit.jupiter.api.Test;

import java.lang.invoke.WrongMethodTypeException;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * MethodHandle 路径的极端边界测试（EB-001 ~ EB-047、EB-052 ~ EB-062）。
 * <p>
 * 用例实现在 {@link MethodInvokerBoundaryMirrorTests} 中，本类只提供 MethodHandle invoker 工厂与路径特有预期。
 */
class MethodHandleInvokerBoundaryTest extends MethodInvokerBoundaryMirrorTests {

    @Override
    protected MethodInvoker invoker(Class<?> declaringClass) {
        return MethodHandleInvoker.of(declaringClass).orElse(null);
    }

    /**
     * EB-056（句柄路径）：零参定长入口调用 1 参方法时，方法句柄类型不匹配由 JDK 自然抛 WrongMethodTypeException。
     */
    @Test
    void eb056ZeroArgEntryOnOneArgMethodThrowsIllegalArgument() {
        int index = localIndex(MethodEntity.class, "addInt", int.class);
        assertThrows(WrongMethodTypeException.class,
                () -> invoker(MethodEntity.class).intInvoke0(index, new MethodEntity()));
    }

    /**
     * EB-053（句柄路径覆写）：0 参索引用 1 参入口调用时，WMTException 自然抛出。
     */
    @Test
    @Override
    void eb053ZeroArgIndexRejectedByOneArgEntries() {
        int zeroArgIndex = localIndex(MethodEntity.class, "getInt");
        assertThrows(WrongMethodTypeException.class,
                () -> invoker(MethodEntity.class).invoke1(zeroArgIndex, new MethodEntity(), 1));
        assertThrows(WrongMethodTypeException.class,
                () -> invoker(MethodEntity.class).invokeInt1(zeroArgIndex, new MethodEntity(), 1));
    }

    /**
     * EB-055（句柄路径覆写）：1 参索引用 0 参入口调用时，WMTException 自然抛出。
     */
    @Test
    @Override
    void eb055SingleMemberDispatchRejectsOtherIndices() {
        SingleArityMethodsEntity entity = new SingleArityMethodsEntity();
        MethodInvoker handleInvoker = invoker(SingleArityMethodsEntity.class);
        int oneArg = localIndex(SingleArityMethodsEntity.class, "oneArg", String.class);
        int twoArg = localIndex(SingleArityMethodsEntity.class, "twoArg", String.class, String.class);
        assertThrows(WrongMethodTypeException.class, () -> handleInvoker.invoke0(oneArg, entity));
        assertThrows(WrongMethodTypeException.class, () -> handleInvoker.invoke1(twoArg, entity, "value"));
    }
}
