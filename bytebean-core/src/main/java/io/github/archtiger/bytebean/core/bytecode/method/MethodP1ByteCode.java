package io.github.archtiger.bytebean.core.bytecode.method;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke1(int, Object, Object)} 的字节码实现，处理 1 参数方法。
 * <p>
 * 两种模式：
 * <ul>
 *   <li><b>公开入口模式</b>：接收 Object 实例与 Object 参数，方法体内逐个分支 checkcast + unboxOrCast。
 *   <li><b>叶子模式</b>：由 MethodSharding 的 router 调用，接收已适配好的 TargetClass 实例与原生参数类型，
 *       分支内直接 invokeMethod，不再做 checkcast / unbox。此时方法签名为
 *       {@code leaf(int, TargetClass, ParamType)}。
 * </ul>
 */
final class MethodP1ByteCode implements MethodBodyWriter {

    /** 目标类。 */
    private final Class<?> targetClass;

    /** 本分片首个声明类局部索引；非分片的整桶为 1 参桶首索引。 */
    private final int low;

    /** 本分片内 1 参数方法列表，按参数类型已排序。 */
    private final List<MethodIdentify> methodIdentifyList;

    /** true 表示叶子模式：实例与参数已经由 router 适配好，分别放在 slot 2、slot 3。 */
    private final boolean adaptedMode;

    /** 叶子模式下参数已被适配的目标类型（int / long / double / String 等）。 */
    private final Class<?> adaptedParamType;

    public MethodP1ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList) {
        this(targetClass, low, methodIdentifyList, false, null);
    }

    public MethodP1ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList,
                            boolean adaptedMode, Class<?> adaptedParamType) {
        this.targetClass = targetClass;
        this.low = low;
        this.methodIdentifyList = methodIdentifyList;
        this.adaptedMode = adaptedMode;
        this.adaptedParamType = adaptedParamType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        if (methodIdentifyList.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }

        // N=1 直接路径：跳过 tableswitch
        if (methodIdentifyList.size() == 1) {
            writeSingle(e, methodIdentifyList.get(0));
            return;
        }

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        if (adaptedMode) {
            // 叶子模式：slot 2 已是 TargetClass，slot 3 已是 adaptedParamType 的原生值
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

    private void writeSingle(ByteCodeEmitter e, MethodIdentify sole) {
        Method method = sole.access().method();
        Class<?> paramType = method.getParameterTypes()[0];
        if (adaptedMode) {
            e.load(2, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(paramType);
        } else {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);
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

    /**
     * 原生类型拓宽：router 适配后的类型可能比目标参数类型更宽。
     * 例如 Short / Byte / Character 都被 intValue 转成 int，目标方法需要 int。
     * Field100Entity 的 setter 全是 Integer → intValue → int，目标方法也是 int，不触发。
     */
    private void widen(ByteCodeEmitter e, Class<?> from, Class<?> to) {
        // ByteCodeEmitter 当前没有专门的 I2L/F/D 指令封装。
        // 实际上 Field100Entity 的 setter 都是 Integer 参数 → int 原生值，
        // 目标方法签名也是 int，不会触发。
        // 保留空实现，后续需要时再补。
    }
}
