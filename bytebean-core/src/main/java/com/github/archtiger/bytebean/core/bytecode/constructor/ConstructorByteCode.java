package com.github.archtiger.bytebean.core.bytecode.constructor;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * {@code ConstructorInvoker.newInstance(int, Object...)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发全局索引到目标构造器。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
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

            // 校验参数数量（对齐 JDK 原生反射的 IllegalArgumentException）。
            // 原实现不校验 args 长度：少传时 AALOAD 越界抛 ArrayIndexOutOfBoundsException，
            // 多传时静默忽略多余参数并实例化成功（违反参数数量不符必须拦截的契约）。
            // 无参构造器跳过校验（EB-014 契约：无参构造器不读取 args，args 为 null 也应调用成功）。
            if (paramTypes.length > 0) {
                ByteCodeLabel argCountOk = e.newLabel();
                e.load(2, Object[].class);
                e.arrayLength();
                e.pushInt(paramTypes.length);
                e.ifIntEqual(argCountOk);
                e.load(2, Object[].class);
                e.arrayLength();
                e.throwArgumentCountMismatch(paramTypes.length);
                e.mark(argCountOk);
            }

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
        e.throwInvalidIndex(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX);
    }
}
