package io.github.archtiger.bytebean.core.internal.bytecode.constructor;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * {@code ConstructorInvoker.newInstance(int, Object...)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发全局索引到目标构造器。
 *
 * @author ZIJIDELU
 */
final class ConstructorByteCode implements MethodBodyWriter {

    private final Class<?> targetClass;

    /**
     * 构造器列表，按全局索引顺序排列
     */
    private final List<ConstructorAccessMeta> constructors;

    public ConstructorByteCode(Class<?> targetClass, List<ConstructorAccessMeta> constructors) {
        this.targetClass = targetClass;
        this.constructors = constructors;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 局部变量表: slot 0=this  slot 1=int index  slot 2=Object[] args

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = e.switchOnIndex(0, constructors.size(), defaultLabel);

        for (int i = 0; i < constructors.size(); i++) {
            e.mark(labels[i]);
            emitConstructorCall(e, targetClass, constructors.get(i).constructor());
        }

        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX);
    }

    // 参数数量校验已上移到 ConstructorByteCodeInvoker，生成分支只做取参与构造调用。
    static void emitConstructorCall(ByteCodeEmitter e, Class<?> targetClass, Constructor<?> constructor) {
        e.newObject(targetClass);
        e.dup();

        Class<?>[] paramTypes = constructor.getParameterTypes();
        e.loadArguments(2, paramTypes);
        e.invokeConstructor(targetClass, paramTypes);
        e.returnValue(Object.class);
    }
}
