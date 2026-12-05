package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.<primitive>Invoke(int, Object, Object...)} 的字节码实现，处理返回基本类型的方法。
 * <p>
 * 通过 tableswitch 分发全局索引到目标方法。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class PrimitiveMethodByteCode implements MethodBodyWriter {

    /**
     * 目标类
     */
    private final Class<?> targetClass;

    /**
     * 所有方法，按全局索引顺序排列
     */
    private final List<MethodIdentify> identifyMethodList;

    /**
     * 基本类型：只处理返回此类型的方法
     */
    private final Class<?> primitiveType;

    public PrimitiveMethodByteCode(Class<?> targetClass, List<MethodIdentify> identifyMethodList, Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.identifyMethodList = identifyMethodList;
        this.primitiveType = primitiveType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 局部变量表: slot 0: this slot 1: int index slot 2: Object instance slot 3: Object[] arguments slot 4: TargetClass castedInstance

        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(4, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[identifyMethodList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        if (!identifyMethodList.isEmpty()) {
            e.tableSwitch(0, identifyMethodList.size() - 1, defaultLabel, labels);
        } else {
            e.gotoLabel(defaultLabel);
        }

        for (int i = 0; i < identifyMethodList.size(); i++) {
            Method method = identifyMethodList.get(i).access().method();
            e.mark(labels[i]);

            // 防御性检查：只处理返回值类型匹配的方法，其余跳到 default 分支，
            // 避免用错误的返回指令（如 IRETURN 返回 long 值）导致 VerifyError
            if (method.getReturnType() != primitiveType) {
                e.gotoLabel(defaultLabel);
                continue;
            }

            e.load(4, targetClass);

            Class<?>[] paramTypes = method.getParameterTypes();
            for (int j = 0; j < paramTypes.length; j++) {
                e.load(3, Object[].class);
                e.pushInt(j);
                e.arrayLoad(Object.class);
                e.unboxOrCast(paramTypes[j]);
            }

            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);
            e.returnValue(primitiveType);
        }

        // default 分支：索引越界 / 返回类型不匹配
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }
}
