package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke0(int, Object)} 的字节码实现，处理 0 参数方法。
 * <p>
 * 分派直接使用声明类局部索引：N=1 时比较唯一合法索引，N>1 时以本片首索引为下界发一张连续 tableswitch。
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class MethodP0ByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 本分片首个声明类局部索引；未分片的 0 参桶为 0。 */
    private final int low;

    /** 无参方法，按局部索引递增排列 */
    private final List<MethodIdentify> methodIdentifyList;

    /** 叶子入口的 slot 2 已是目标类型；公开入口仍需从 Object 强转。 */
    private final boolean targetInstanceAtSlot2;

    public MethodP0ByteCode(Class<?> targetClass, List<MethodIdentify> methodIdentifyList) {
        this(targetClass, 0, methodIdentifyList, false);
    }

    public MethodP0ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList,
                            boolean targetInstanceAtSlot2) {
        this.targetClass = targetClass;
        this.low = low;
        this.methodIdentifyList = methodIdentifyList;
        this.targetInstanceAtSlot2 = targetInstanceAtSlot2;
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

        // 公开入口在 slot 3 保存强转后的实例；分片叶子直接复用 slot 2 的目标类型实例。
        int instanceSlot = 2;
        if (!targetInstanceAtSlot2) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(3, targetClass);
            instanceSlot = 3;
        }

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

            e.load(instanceSlot, targetClass);
            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());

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
        int instanceSlot = 2;
        if (!targetInstanceAtSlot2) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(3, targetClass);
            instanceSlot = 3;
        }

        ByteCodeLabel invalidLabel = e.newLabel();
        e.load(1, int.class);
        e.pushInt(expectedIndex);
        e.ifIntNotEqual(invalidLabel);

        Method method = sole.access().method();
        e.load(instanceSlot, targetClass);
        e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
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
