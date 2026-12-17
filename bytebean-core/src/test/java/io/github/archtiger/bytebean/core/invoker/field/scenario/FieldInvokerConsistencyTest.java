package io.github.archtiger.bytebean.core.invoker.field.scenario;

import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.internal.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.internal.invoker.field.FieldVarHandleInvoker;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 两条基础字段路径的异常优先级一致性测试（DF-009）。
 * <p>
 * 只验证实例类型错误与非法索引并存时两条路径的拦截结果一致；单错场景由 EB 覆盖。
 */
class FieldInvokerConsistencyTest {

    /**
     * DF-009：非法索引与非目标类型实例并存时，两条路径均以实例类型错误优先，抛 ClassCastException。
     */
    @Test
    void df009_typeMismatchTakesPrecedenceOverInvalidIndexOnBothPaths() {
        final RawFieldInvoker byteCodeInvoker =
                Objects.requireNonNull(FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class));
        final FieldVarHandleInvoker varHandleInvoker =
                FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        final Object wrongInstance = new Object();
        final int illegalIndex = -1;

        assertThrows(ClassCastException.class,
                () -> byteCodeInvoker.getInt(illegalIndex, wrongInstance),
                "字节码路径应先做实例强转，类型错误优先于非法索引");
        assertThrows(ClassCastException.class,
                () -> varHandleInvoker.getInt(illegalIndex, wrongInstance),
                "VarHandle 路径应先做实例强转，类型错误优先于非法索引");
    }
}
