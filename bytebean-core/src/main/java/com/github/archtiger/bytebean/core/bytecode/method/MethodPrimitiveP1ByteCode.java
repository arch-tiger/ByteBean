package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke<Primitive>1(int, Object, <primitive>)} 的字节码实现，处理首参数为基本类型的 1 参数方法。
 * <p>
 * 通过 tableswitch 分发全局索引到目标方法。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class MethodPrimitiveP1ByteCode implements MethodBodyWriter {

    /**
     * 目标类
     */
    private final Class<?> targetClass;

    /**
     * 1 参数方法，按全局索引顺序排列
     */
    private final List<MethodIdentify> identifyMethodList;

    /**
     * 基本类型：只处理首参数为此类型的方法
     */
    private final Class<?> primitiveType;

    public MethodPrimitiveP1ByteCode(Class<?> targetClass, List<MethodIdentify> identifyMethodList, Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.identifyMethodList = identifyMethodList;
        this.primitiveType = primitiveType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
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

        if (!identifyMethodList.isEmpty()) {
            e.tableSwitch(identifyMethodList.get(0).index(),
                    identifyMethodList.get(identifyMethodList.size() - 1).index(), defaultLabel, labels);
        } else {
            e.gotoLabel(defaultLabel);
        }

        for (int i = 0; i < identifyMethodList.size(); i++) {
            Method method = identifyMethodList.get(i).access().method();
            e.mark(labels[i]);

            // 防御性检查：基本类型加载指令（如 ILOAD、LLOAD）如果类型不匹配，
            // 会导致 VerifyError 或更严重的 JVM 行为，必须在此拦截
            Class<?>[] paramTypes = method.getParameterTypes();
            if (paramTypes.length != 1 || paramTypes[0] != primitiveType) {
                e.gotoLabel(defaultLabel);
                continue;
            }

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

        // default 分支：索引越界 / 参数类型不匹配
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }
}
