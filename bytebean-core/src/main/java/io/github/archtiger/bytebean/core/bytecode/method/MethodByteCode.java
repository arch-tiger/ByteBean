package io.github.archtiger.bytebean.core.bytecode.method;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke(int, Object, Object...)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发声明类局部索引到目标方法，支持任意参数数量。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class MethodByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 全部方法，按声明类局部索引顺序排列（{@code MethodGroup.filterDeclared} 结果） */
    private final List<MethodIdentify> methodIdentifyList;

    public MethodByteCode(Class<?> targetClass, List<MethodIdentify> methodIdentifyList) {
        this.targetClass = targetClass;
        this.methodIdentifyList = methodIdentifyList;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 空列表：任何索引都只能落到兜底，方法体只留抛异常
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

        // 方法签名: invoke(int index, Object instance, Object... arguments)
        // 局部变量表:
        //   slot 0: this  slot 1: index  slot 2: instance
        //   slot 3: Object[] arguments  slot 4: castedInstance（避开 slot 3）

        // instance 强转放在 switch 外部一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(4, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        // 分派直接使用声明类局部索引，一次跳表 O(1)
        e.tableSwitch(0, methodIdentifyList.size() - 1, defaultLabel, labels);

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            e.load(4, targetClass);

            Class<?>[] paramTypes = method.getParameterTypes();
            for (int j = 0; j < paramTypes.length; j++) {
                e.load(3, Object[].class);
                e.pushInt(j);
                e.arrayLoad(Object.class);
                e.unboxOrCast(paramTypes[j]);
            }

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
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(4, targetClass);

        ByteCodeLabel invalidLabel = e.newLabel();
        e.load(1, int.class);
        e.pushInt(expectedIndex);
        e.ifIntNotEqual(invalidLabel);

        e.load(4, targetClass);

        Class<?>[] paramTypes = method.getParameterTypes();
        for (int j = 0; j < paramTypes.length; j++) {
            e.load(3, Object[].class);
            e.pushInt(j);
            e.arrayLoad(Object.class);
            e.unboxOrCast(paramTypes[j]);
        }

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
