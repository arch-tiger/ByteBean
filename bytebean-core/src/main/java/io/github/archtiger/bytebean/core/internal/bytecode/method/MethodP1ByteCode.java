package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke1(int, Object, Object)} 的字节码实现，处理 1 参数方法。
 * <p>
 * 两种模式：
 * <ul>
 *   <li><b>公开入口模式</b>：接收 Object 实例与 Object 参数，方法体内先 checkcast 实例到 slot 4，
 *       分支内对参数 unboxOrCast。
 *   <li><b>叶子模式</b>：由 MethodSharding 的 router 调用，实例已在 slot 2 强转为 TargetClass，
 *       参数仍为 slot 3 的 Object，分支内只做参数 unboxOrCast，不再 checkcast 实例。
 *       此时方法签名为 {@code leaf(int, TargetClass, Object)}。
 * </ul>
 */
final class MethodP1ByteCode implements MethodBodyWriter {

    /** 目标类。 */
    private final Class<?> targetClass;

    /** 本分片首个声明类局部索引；非分片的整桶为 1 参桶首索引。 */
    private final int low;

    /** 本分片内 1 参数方法列表，按参数类型已排序。 */
    private final List<MethodIdentify> methodIdentifyList;

    /** true 表示叶子模式：实例已经由 router 强转为 TargetClass 放在 slot 2；参数仍为 slot 3 的 Object。 */
    private final boolean adaptedMode;

    public MethodP1ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList) {
        this(targetClass, low, methodIdentifyList, false);
    }

    public MethodP1ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList,
                            boolean adaptedMode) {
        this.targetClass = targetClass;
        this.low = low;
        this.methodIdentifyList = methodIdentifyList;
        this.adaptedMode = adaptedMode;
    }

    @Override
    public void write(ByteCodeEmitter e) {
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

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        if (adaptedMode) {
            // 叶子模式：slot 2 已是 TargetClass，slot 3 仍为 Object 参数，按分支 unboxOrCast
            e.load(1, int.class); // index
        } else {
            // 公开入口：checkcast 实例到 slot 4，参数保持在 slot 3
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);
            e.load(1, int.class);
        }

        e.tableSwitch(low, low + methodIdentifyList.size() - 1, defaultLabel, labels);

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            Class<?> paramType = method.getParameterTypes()[0];

            if (adaptedMode) {
                e.load(2, targetClass);
                e.load(3, Object.class);
                e.unboxOrCast(paramType);
            } else {
                e.load(4, targetClass);
                e.load(3, Object.class);
                e.unboxOrCast(paramType);
            }

            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());

            if (method.getReturnType() == void.class) {
                e.pushNull();
            } else {
                e.box(method.getReturnType());
            }
            e.returnValue(Object.class);
        }

        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }

    private void writeSingle(ByteCodeEmitter e, MethodIdentify sole, int expectedIndex) {
        Method method = sole.access().method();
        Class<?> paramType = method.getParameterTypes()[0];
        if (adaptedMode) {
            ByteCodeLabel invalidLabel = e.newLabel();
            e.load(1, int.class);
            e.pushInt(expectedIndex);
            e.ifIntNotEqual(invalidLabel);

            e.load(2, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(paramType);
            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
            if (method.getReturnType() == void.class) {
                e.pushNull();
            } else {
                e.box(method.getReturnType());
            }
            e.returnValue(Object.class);

            e.mark(invalidLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        } else {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);

            ByteCodeLabel invalidLabel = e.newLabel();
            e.load(1, int.class);
            e.pushInt(expectedIndex);
            e.ifIntNotEqual(invalidLabel);

            e.load(4, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(paramType);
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
}
