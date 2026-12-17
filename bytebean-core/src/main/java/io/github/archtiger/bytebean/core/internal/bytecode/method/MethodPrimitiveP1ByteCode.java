package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke<Primitive>1(int, Object, <primitive>)} 的字节码实现，处理首参数为基本类型的 1 参数方法。
 * <p>
 * 分派直接使用声明类局部索引；{@code low} 为该基本参数类型连续段的首个局部索引，
 * 列表已按生成器预筛为该参数类型，default 分支负责非法索引。
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class MethodPrimitiveP1ByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 该基本参数类型连续段的首个声明类局部索引 */
    private final int low;

    /** 该基本参数类型的方法，按局部索引递增排列 */
    private final List<MethodIdentify> identifyMethodList;

    /** 基本类型，决定实参加载指令 */
    private final Class<?> primitiveType;

    public MethodPrimitiveP1ByteCode(Class<?> targetClass, int low, List<MethodIdentify> identifyMethodList,
                                     Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.low = low;
        this.identifyMethodList = identifyMethodList;
        this.primitiveType = primitiveType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 无该参数类型的方法：方法体只留兜底
        if (identifyMethodList.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }

        // 局部变量表: slot 0: this slot 1: int index slot 2: Object instance slot 3: <primitive> arg slot 3 + valueSlotSize: TargetClass castedInstance

        int valueSlotSize = ByteCodeEmitter.slotSize(primitiveType);
        int castedInstanceSlot = 3 + valueSlotSize;

        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(castedInstanceSlot, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[identifyMethodList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        e.tableSwitch(low, low + identifyMethodList.size() - 1, defaultLabel, labels);

        for (int i = 0; i < identifyMethodList.size(); i++) {
            Method method = identifyMethodList.get(i).access().method();
            e.mark(labels[i]);

            Class<?>[] paramTypes = method.getParameterTypes();

            e.load(castedInstanceSlot, targetClass);
            e.load(3, primitiveType);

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
}
