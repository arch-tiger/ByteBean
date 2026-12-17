package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke(int, Object, Object...)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发声明类局部索引到目标方法，支持任意参数数量。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 * <p>
 * 本类同时作为通用 invoke 的单片公开入口与分片叶子实现：
 * <ul>
 *   <li>公开入口：instance 在 slot 2 是 Object，需要 checkcast 后存 slot 4</li>
 *   <li>分片叶子：router 已 checkcast，instance 在 slot 2 已是 TargetClass；tableswitch 下界取分片首索引 {@code low}</li>
 * </ul>
 *
 * @author ZIJIDELU
 */
final class MethodByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 本分片首个声明类局部索引；未分片的通用入口为 0。 */
    private final int low;

    /** 全部方法，按声明类局部索引顺序排列（{@code MethodGroup.filterDeclared} 结果） */
    private final List<MethodIdentify> methodIdentifyList;

    /** 叶子入口的 slot 2 已是目标类型；公开入口仍需从 Object 强转。 */
    private final boolean targetInstanceAtSlot2;

    public MethodByteCode(Class<?> targetClass, List<MethodIdentify> methodIdentifyList) {
        this(targetClass, 0, methodIdentifyList, false);
    }

    public MethodByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList,
                         boolean targetInstanceAtSlot2) {
        this.targetClass = targetClass;
        this.low = low;
        this.methodIdentifyList = methodIdentifyList;
        this.targetInstanceAtSlot2 = targetInstanceAtSlot2;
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
        // 叶子签名: leafXXX(int index, TargetClass instance, Object[] arguments)
        // 局部变量表 slot 布局一致：slot 0=this, slot 1=index, slot 2=instance, slot 3=arguments
        // 公开入口额外在 slot 4 存强转后的 TargetClass instance

        int instanceSlot = 2;
        if (!targetInstanceAtSlot2) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);
            instanceSlot = 4;
        }

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        // 分派直接使用声明类局部索引，一次跳表 O(1)
        e.tableSwitch(low, low + methodIdentifyList.size() - 1, defaultLabel, labels);

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            e.load(instanceSlot, targetClass);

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

        int instanceSlot = 2;
        if (!targetInstanceAtSlot2) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);
            instanceSlot = 4;
        }

        ByteCodeLabel invalidLabel = e.newLabel();
        e.load(1, int.class);
        e.pushInt(expectedIndex);
        e.ifIntNotEqual(invalidLabel);

        e.load(instanceSlot, targetClass);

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
