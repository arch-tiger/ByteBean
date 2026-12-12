package io.github.archtiger.bytebean.core.bytecode.method;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.<primitive>Invoke(int, Object, Object...)} 的字节码实现，处理返回基本类型的方法。
 * <p>
 * 入口序号已由 {@code MethodByteCodeInvoker} 按返回类型映射表换算为 {@code 0..k-1}，
 * 列表已按生成器预筛为该返回类型，本类只发一张连续跳转表。
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class PrimitiveMethodByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 该返回类型的方法，按入口序号排列 */
    private final List<MethodIdentify> identifyMethodList;

    /** 基本返回类型，决定返回指令 */
    private final Class<?> primitiveType;

    public PrimitiveMethodByteCode(Class<?> targetClass, List<MethodIdentify> identifyMethodList, Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.identifyMethodList = identifyMethodList;
        this.primitiveType = primitiveType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 无该返回类型的方法：方法体只留兜底
        if (identifyMethodList.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }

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

        e.tableSwitch(0, identifyMethodList.size() - 1, defaultLabel, labels);

        for (int i = 0; i < identifyMethodList.size(); i++) {
            Method method = identifyMethodList.get(i).access().method();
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
            e.returnValue(primitiveType);
        }

        // 不可达兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }
}
