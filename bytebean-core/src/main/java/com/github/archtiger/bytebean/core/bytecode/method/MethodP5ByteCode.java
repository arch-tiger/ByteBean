package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke5(int, Object, Object, Object, Object, Object, Object)} 的字节码实现，处理 5 参数方法。
 * <p>
 * 通过 tableswitch 分发全局索引到目标方法。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class MethodP5ByteCode implements MethodBodyWriter {

    /**
     * 目标类
     */
    private final Class<?> targetClass;

    /**
     * 5 参数方法，按全局索引顺序排列
     */
    private final List<MethodIdentify> methodIdentifyList;

    public MethodP5ByteCode(Class<?> targetClass, List<MethodIdentify> methodIdentifyList) {
        this.targetClass = targetClass;
        this.methodIdentifyList = methodIdentifyList;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 局部变量表: slot 0: this slot 1: int index slot 2: Object instance slot 3: Object arg1 slot 4: Object arg2 slot 5: Object arg3 slot 6: Object arg4 slot 7: Object arg5 slot 8: TargetClass castedInstance

        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(8, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        if (!methodIdentifyList.isEmpty()) {
            e.tableSwitch(methodIdentifyList.get(0).index(),
                    methodIdentifyList.get(methodIdentifyList.size() - 1).index(), defaultLabel, labels);
        } else {
            e.gotoLabel(defaultLabel);
        }

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            // 防御性检查：method5List 按参数数量分桶，理论上只含五参方法
            if (method.getParameterCount() != 5) {
                e.gotoLabel(defaultLabel);
                continue;
            }

            Class<?>[] paramTypes = method.getParameterTypes();

            e.load(8, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(paramTypes[0]);
            e.load(4, Object.class);
            e.unboxOrCast(paramTypes[1]);
            e.load(5, Object.class);
            e.unboxOrCast(paramTypes[2]);
            e.load(6, Object.class);
            e.unboxOrCast(paramTypes[3]);
            e.load(7, Object.class);
            e.unboxOrCast(paramTypes[4]);

            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);

            if (method.getReturnType() == void.class) {
                e.pushNull();
            } else {
                e.box(method.getReturnType());
            }
            e.returnValue(Object.class);
        }

        // default 分支：索引越界 / 参数数量不匹配
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }
}
