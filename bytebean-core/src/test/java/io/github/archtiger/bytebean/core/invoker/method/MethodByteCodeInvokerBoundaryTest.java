package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.PrimitiveZeroArgParentEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SingleArityMethodsEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 字节码路径的极端边界测试（EB-001 ~ EB-047、EB-052 ~ EB-062、EB-064）。
 * <p>
 * 用例实现在 {@link MethodInvokerBoundaryMirrorTests} 中，本类只提供字节码 invoker 工厂与路径特有预期。
 */
class MethodByteCodeInvokerBoundaryTest extends MethodInvokerBoundaryMirrorTests {

    @Override
    protected MethodInvoker invoker(Class<?> declaringClass) {
        return Objects.requireNonNull(MethodByteCodeInvoker.of(declaringClass).orElse(null));
    }

    /**
     * EB-056（字节码路径）：零参定长入口调用 1 参方法时，加载空的参数数组，抛 ArrayIndexOutOfBoundsException。
     */
    @Test
    void eb056ZeroArgEntryOnOneArgMethodThrowsArrayIndexOutOfBounds() {
        int index = localIndex(MethodEntity.class, "addInt", int.class);
        assertThrows(ArrayIndexOutOfBoundsException.class,
                () -> invoker(MethodEntity.class).intInvoke0(index, new MethodEntity()));
    }

    /**
     * EB-064：生成类只为存在对应返回类型零参方法的类型声明零参定长入口。
     */
    @Test
    void eb064GeneratedPrimitiveZeroArgEntriesMatchReturnTypes() {
        assertEquals(Set.of("intInvoke0", "longInvoke0", "floatInvoke0", "doubleInvoke0",
                        "booleanInvoke0", "byteInvoke0", "shortInvoke0", "charInvoke0"),
                declaredPrimitiveZeroArgEntries(invoker(MethodEntity.class)));
        assertEquals(Set.of("intInvoke0"),
                declaredPrimitiveZeroArgEntries(invoker(PrimitiveZeroArgParentEntity.class)));
        assertEquals(Set.of(),
                declaredPrimitiveZeroArgEntries(invoker(SingleArityMethodsEntity.class)));
    }

    private static Set<String> declaredPrimitiveZeroArgEntries(MethodInvoker invoker) {
        return Arrays.stream(invoker.getClass().getDeclaredMethods())
                .filter(method -> method.getName().endsWith("Invoke0")
                        && method.getParameterCount() == 2
                        && method.getParameterTypes()[0] == int.class
                        && method.getParameterTypes()[1] == Object.class)
                .map(Method::getName)
                .collect(Collectors.toSet());
    }
}
