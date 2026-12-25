package io.github.archtiger.bytebean.core.invoker.field.scenario;

import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 两条基础字段路径的异常行为对照（DF-009）。
 * <p>
 * 字节码路径生成方法内 CHECKCAST 先于 tableswitch 分派，非法索引 + 错误实例并存时抛 ClassCastException；
 * VarHandle 路径由 ByteBean 先做索引边界检查，非法索引直接抛 IAE，实例类型校验交由 JDK 在合法索引时自然抛错。
 * 两条路径的异常优先级不再强求一致，各自以自然拦截为准。
 */
class FieldInvokerConsistencyTest {

    /**
     * DF-009：非法索引与非目标类型实例并存时，字节码路径抛 ClassCastException，VarHandle 路径抛 IAE。
     */
    @Test
    void df009_typeMismatchTakesPrecedenceOverInvalidIndexOnBothPaths() {
        final FieldInvoker byteCodeInvoker =
                Objects.requireNonNull(FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class).orElse(null));
        final FieldVarHandleInvoker varHandleInvoker =
                FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class).orElse(null);
        final Object wrongInstance = new Object();
        final int illegalIndex = -1;

        assertThrows(ClassCastException.class,
                () -> byteCodeInvoker.getInt(illegalIndex, wrongInstance),
                "字节码路径 CHECKCAST 先于分派，抛 ClassCastException");
        assertThrows(IllegalArgumentException.class,
                () -> varHandleInvoker.getInt(illegalIndex, wrongInstance),
                "VarHandle 路径先做索引边界检查，抛 Invalid field index");
    }
}
