package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.bytecode.ShardingSupport;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;

import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code MethodInvoker.invoke0(int, Object)} 的字节码实现，处理 0 参数方法。
 * <p>
 * 分派直接使用声明类局部索引：N=1 时比较唯一合法索引，N>1 时以本片首索引为下界发一张连续 tableswitch。
 *
 * @author ZIJIDELU
 */
final class MethodP0ByteCode implements MethodBodyWriter {

    private final Class<?> targetClass;

    /**
     * 本分片首个声明类局部索引；未分片的 0 参桶为 0。
     */
    private final int low;

    /**
     * 无参方法，按局部索引递增排列
     */
    private final List<MethodIdentify> methodIdentifyList;

    /**
     * 叶子入口的 slot 2 已是目标类型；公开入口仍需从 Object 强转。
     */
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
        if (MethodByteCode.writeEmptyOrSingle(e, methodIdentifyList, sole -> writeSingle(e, sole, sole.index()))) {
            return;
        }

        // 公开入口在 slot 3 保存强转后的实例；分片叶子直接复用 slot 2 的目标类型实例。
        int instanceSlot = e.castInstanceIfNeeded(2, 3, targetClass, targetInstanceAtSlot2);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = e.switchOnIndex(low, methodIdentifyList.size(), defaultLabel);

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            e.load(instanceSlot, targetClass);
            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
            e.returnBoxed(method.getReturnType());
        }

        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }

    private void writeSingle(ByteCodeEmitter e, MethodIdentify sole, int expectedIndex) {
        int instanceSlot = e.castInstanceIfNeeded(2, 3, targetClass, targetInstanceAtSlot2);

        ByteCodeLabel invalidLabel = ShardingSupport.emitSingleIndexCheck(e, expectedIndex);

        Method method = sole.access().method();
        e.load(instanceSlot, targetClass);
        e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
        e.returnBoxed(method.getReturnType());

        e.mark(invalidLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }
}
