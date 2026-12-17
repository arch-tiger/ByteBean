package io.github.archtiger.bytebean.core.internal.bytecode.constructor;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * {@code ConstructorInvoker.newInstance(int, Object...)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发全局索引到目标构造器。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class ConstructorByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 构造器列表，按全局索引顺序排列 */
    private final List<ConstructorAccessMeta> constructors;

    public ConstructorByteCode(Class<?> targetClass, List<ConstructorAccessMeta> constructors) {
        this.targetClass = targetClass;
        this.constructors = constructors;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 方法签名: Object newInstance(int index, Object... args)
        // 局部变量表: slot 0=this  slot 1=int index  slot 2=Object[] args

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[constructors.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        e.tableSwitch(0, constructors.size() - 1, defaultLabel, labels);

        for (int i = 0; i < constructors.size(); i++) {
            Constructor<?> constructor = constructors.get(i).constructor();
            e.mark(labels[i]);

            e.newObject(targetClass);
            e.dup();

            Class<?>[] paramTypes = constructor.getParameterTypes();

            // 参数数量校验已上移到 ConstructorByteCodeInvoker，生成分支只做取参与构造调用。
            for (int j = 0; j < paramTypes.length; j++) {
                e.load(2, Object[].class);
                e.pushInt(j);
                e.arrayLoad(Object.class);
                e.unboxOrCast(paramTypes[j]);
            }

            e.invokeConstructor(targetClass, paramTypes);
            e.returnValue(Object.class);
        }

        // 索引越界兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX);
    }
}
