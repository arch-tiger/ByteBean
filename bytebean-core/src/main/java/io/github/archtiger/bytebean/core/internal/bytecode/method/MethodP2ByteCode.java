package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke2(int, Object, Object, Object)} 的字节码实现，处理 2 参数方法。
 * <p>
 * 分派直接使用声明类局部索引；{@code low} 为 2 参桶首个局部索引，default 分支负责非法索引。
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class MethodP2ByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 2 参桶首个声明类局部索引 */
    private final int low;

    /** 2 参数方法，按局部索引递增排列 */
    private final List<MethodIdentify> methodIdentifyList;

    public MethodP2ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList) {
        this.targetClass = targetClass;
        this.low = low;
        this.methodIdentifyList = methodIdentifyList;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 空桶：任何索引都只能落到兜底，方法体只留抛异常
        if (methodIdentifyList.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }

        // N=1 直接路径：跳过 tableswitch，仅比较唯一合法索引
        if (methodIdentifyList.size() == 1) {
            MethodIdentify sole = methodIdentifyList.get(0);
            writeSingle(e, sole, sole.index());
            return;
        }

        // 局部变量表: slot 0: this slot 1: int index slot 2: Object instance slot 3: Object arg1 slot 4: Object arg2 slot 5: TargetClass castedInstance

        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(5, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        e.tableSwitch(low, low + methodIdentifyList.size() - 1, defaultLabel, labels);

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            Class<?>[] paramTypes = method.getParameterTypes();

            e.load(5, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(paramTypes[0]);
            e.load(4, Object.class);
            e.unboxOrCast(paramTypes[1]);

            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);

            if (method.getReturnType() == void.class) {
                e.pushNull();
            } else {
                e.box(method.getReturnType());
            }
            e.returnValue(Object.class);
        }

        // 非法索引兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }

    private void writeSingle(ByteCodeEmitter e, MethodIdentify sole, int expectedIndex) {
        Method method = sole.access().method();
        Class<?>[] paramTypes = method.getParameterTypes();
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(5, targetClass);

        ByteCodeLabel invalidLabel = e.newLabel();
        e.load(1, int.class);
        e.pushInt(expectedIndex);
        e.ifIntNotEqual(invalidLabel);

        e.load(5, targetClass);
        e.load(3, Object.class);
        e.unboxOrCast(paramTypes[0]);
        e.load(4, Object.class);
        e.unboxOrCast(paramTypes[1]);
        e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);
        if (method.getReturnType() == void.class) {
            e.pushNull();
        } else {
            e.box(method.getReturnType());
        }
        e.returnValue(Object.class);

        e.mark(invalidLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }
}
