package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.bytecode.ShardingSupport;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;

/**
 * {@code MethodInvoker.invoke(int, Object, Object...)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发声明类局部索引到目标方法，支持任意参数数量。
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

    private final Class<?> targetClass;

    /**
     * 本分片首个声明类局部索引；未分片的通用入口为 0。
     */
    private final int low;

    /**
     * 全部方法，按声明类局部索引顺序排列（{@code MethodGroup.filterDeclared} 结果）
     */
    private final List<MethodIdentify> methodIdentifyList;

    /**
     * 叶子入口的 slot 2 已是目标类型；公开入口仍需从 Object 强转。
     */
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
        if (writeEmptyOrSingle(e, methodIdentifyList, sole -> writeSingle(e, sole, sole.index()))) {
            return;
        }

        // 局部变量表 slot 布局一致：slot 0=this, slot 1=index, slot 2=instance, slot 3=arguments
        // 公开入口额外在 slot 4 存强转后的 TargetClass instance
        int instanceSlot = e.castInstanceIfNeeded(2, 4, targetClass, targetInstanceAtSlot2);

        ByteCodeLabel defaultLabel = e.newLabel();
        // 分派直接使用声明类局部索引，一次跳表 O(1)
        ByteCodeLabel[] labels = e.switchOnIndex(low, methodIdentifyList.size(), defaultLabel);

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            e.load(instanceSlot, targetClass);
            writeCall(e, method);
        }

        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }

    /**
     * 空列表只留非法索引兜底，单元素走 N=1 直路径；返回 true 表示方法体已写完。
     */
    static boolean writeEmptyOrSingle(ByteCodeEmitter e, List<MethodIdentify> methods,
                                      Consumer<MethodIdentify> singleWriter) {
        if (methods.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return true;
        }
        if (methods.size() == 1) {
            singleWriter.accept(methods.get(0));
            return true;
        }
        return false;
    }

    private void writeSingle(ByteCodeEmitter e, MethodIdentify sole, int expectedIndex) {
        Method method = sole.access().method();
        int instanceSlot = e.castInstanceIfNeeded(2, 4, targetClass, targetInstanceAtSlot2);

        ByteCodeLabel invalidLabel = ShardingSupport.emitSingleIndexCheck(e, expectedIndex);

        e.load(instanceSlot, targetClass);
        writeCall(e, method);

        e.mark(invalidLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }

    private void writeCall(ByteCodeEmitter e, Method method) {
        Class<?>[] paramTypes = method.getParameterTypes();
        e.loadArguments(3, paramTypes);
        e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);
        e.returnBoxed(method.getReturnType());
    }
}
