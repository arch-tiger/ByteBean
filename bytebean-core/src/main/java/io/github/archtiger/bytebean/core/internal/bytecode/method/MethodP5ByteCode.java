package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke5(int, Object, Object, Object, Object, Object, Object)} 的字节码实现，处理 5 参数方法。
 * <p>
 * 分派直接使用声明类局部索引；{@code low} 为 5 参桶首个局部索引，default 分支负责非法索引。
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class MethodP5ByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 5 参桶首个声明类局部索引 */
    private final int low;

    /** 5 参数方法，按局部索引递增排列 */
    private final List<MethodIdentify> methodIdentifyList;

    public MethodP5ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList) {
        this.targetClass = targetClass;
        this.low = low;
        this.methodIdentifyList = methodIdentifyList;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        if (methodIdentifyList.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }

        if (methodIdentifyList.size() == 1) {
            MethodIdentify sole = methodIdentifyList.get(0);
            writeSingle(e, sole, sole.index());
            return;
        }

        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(8, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = e.newLabel();

        e.tableSwitch(low, low + methodIdentifyList.size() - 1, defaultLabel, labels);

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);
            Class<?>[] paramTypes = method.getParameterTypes();
            e.load(8, targetClass);
            e.load(3, Object.class); e.unboxOrCast(paramTypes[0]);
            e.load(4, Object.class); e.unboxOrCast(paramTypes[1]);
            e.load(5, Object.class); e.unboxOrCast(paramTypes[2]);
            e.load(6, Object.class); e.unboxOrCast(paramTypes[3]);
            e.load(7, Object.class); e.unboxOrCast(paramTypes[4]);
            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);
            if (method.getReturnType() == void.class) e.pushNull();
            else e.box(method.getReturnType());
            e.returnValue(Object.class);
        }

        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }

    private void writeSingle(ByteCodeEmitter e, MethodIdentify sole, int expectedIndex) {
        Method method = sole.access().method();
        Class<?>[] paramTypes = method.getParameterTypes();
        e.load(2, Object.class); e.checkCast(targetClass); e.store(8, targetClass);

        ByteCodeLabel invalidLabel = e.newLabel();
        e.load(1, int.class); e.pushInt(expectedIndex); e.ifIntNotEqual(invalidLabel);

        e.load(8, targetClass);
        e.load(3, Object.class); e.unboxOrCast(paramTypes[0]);
        e.load(4, Object.class); e.unboxOrCast(paramTypes[1]);
        e.load(5, Object.class); e.unboxOrCast(paramTypes[2]);
        e.load(6, Object.class); e.unboxOrCast(paramTypes[3]);
        e.load(7, Object.class); e.unboxOrCast(paramTypes[4]);
        e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);
        if (method.getReturnType() == void.class) e.pushNull();
        else e.box(method.getReturnType());
        e.returnValue(Object.class);

        e.mark(invalidLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }
}
