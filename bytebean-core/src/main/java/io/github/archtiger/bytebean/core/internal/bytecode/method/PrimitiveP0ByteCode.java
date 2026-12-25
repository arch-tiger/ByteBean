package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.ReflectUtil;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.bytecode.ShardingSupport;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 基本类型零参定长入口 {@code <t>Invoke0(int, Object)} 的字节码实现。
 * <p>
 * 只处理 0 参桶中返回类型匹配的连续段：公开入口先在类型段外回退到同类型变长入口并传共享零长数组，
 * 分片叶子直接返回基本类型，不装箱；直接调用目标方法。
 */
final class PrimitiveP0ByteCode implements MethodBodyWriter {

    private final Class<?> targetClass;
    private final int low;
    private final List<MethodIdentify> methods;
    private final Class<?> primitiveType;

    /**
     * true 表示分片叶子：slot 2 已是目标类型，跳过 checkcast 且不回退变长入口。
     */
    private final boolean targetInstanceAtSlot2;

    PrimitiveP0ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methods,
                        Class<?> primitiveType, boolean targetInstanceAtSlot2) {
        this.targetClass = targetClass;
        this.low = low;
        this.methods = methods;
        this.primitiveType = primitiveType;
        this.targetInstanceAtSlot2 = targetInstanceAtSlot2;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        if (methods.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }

        if (!targetInstanceAtSlot2) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(2, targetClass);
        }

        if (methods.size() == 1) {
            writeSingle(e, methods.get(0), methods.get(0).index());
            return;
        }

        ByteCodeLabel fallbackLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methods.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        e.load(1, int.class);
        e.tableSwitch(low, low + methods.size() - 1, fallbackLabel, labels);

        for (int i = 0; i < methods.size(); i++) {
            Method method = methods.get(i).access().method();
            e.mark(labels[i]);
            e.load(2, targetClass);
            e.invokeMethod(targetClass, method.getName(), primitiveType, method.getParameterTypes());
            e.returnValue(primitiveType);
        }

        e.mark(fallbackLabel);
        writeFallback(e);
    }

    private void writeSingle(ByteCodeEmitter e, MethodIdentify sole, int expectedIndex) {
        Method method = sole.access().method();
        ByteCodeLabel fallbackLabel = ShardingSupport.emitSingleIndexCheck(e, expectedIndex);

        e.load(2, targetClass);
        e.invokeMethod(targetClass, method.getName(), primitiveType, method.getParameterTypes());
        e.returnValue(primitiveType);

        e.mark(fallbackLabel);
        writeFallback(e);
    }

    private void writeFallback(ByteCodeEmitter e) {
        if (targetInstanceAtSlot2) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }
        writeVarargsFallback(e, primitiveType, targetClass);
    }

    static void writeVarargsFallback(ByteCodeEmitter e, Class<?> primitiveType, Class<?> instanceType) {
        e.load(0, Object.class);
        e.load(1, int.class);
        e.load(2, instanceType);
        e.getStaticField(ReflectUtil.class, "EMPTY_PARAMS", Object[].class);
        e.invokeSelfPublic(primitiveType.getName() + "Invoke", primitiveType,
                int.class, Object.class, Object[].class);
        e.returnValue(primitiveType);
    }
}
