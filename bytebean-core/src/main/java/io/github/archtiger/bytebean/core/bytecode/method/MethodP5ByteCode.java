package io.github.archtiger.bytebean.core.bytecode.method;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke5(int, Object, Object, Object, Object, Object, Object)} 的字节码实现，处理 5 参数方法。
 * <p>
 * 入口序号已由 {@code MethodByteCodeInvoker} 换算为 {@code 0..k-1}，本类只发一张连续跳转表。
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class MethodP5ByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 5 参数方法，按入口序号排列 */
    private final List<MethodIdentify> methodIdentifyList;

    public MethodP5ByteCode(Class<?> targetClass, List<MethodIdentify> methodIdentifyList) {
        this.targetClass = targetClass;
        this.methodIdentifyList = methodIdentifyList;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 空桶：任何索引都只能落到兜底，方法体只留抛异常
        if (methodIdentifyList.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }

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

        e.tableSwitch(0, methodIdentifyList.size() - 1, defaultLabel, labels);

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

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

        // 不可达兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }
}
