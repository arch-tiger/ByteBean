package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 通用方法调用字节码实现，为 MethodInvoker 生成高性能方法调用字节码。
 * <p>
 * 该类通过 tableswitch 指令实现方法索引到方法调用的快速分发，支持任意参数数量（含超过 5 参的方法）。
 * <p>
 * 生成的字节码具有以下特点：
 * <ul>
 *   <li>在方法入口处一次性完成 instance 的类型转换，避免在 switch 分支内重复检查</li>
 *   <li>使用 tableswitch 实现 O(1) 索引到方法的映射</li>
 *   <li>参数从 {@code Object[]} 中逐个读取，按形参类型自动拆箱或强转</li>
 *   <li>对基本类型返回值执行自动装箱，{@code void} 方法返回 {@code null}</li>
 *   <li>索引越界时抛出 IllegalArgumentException</li>
 * </ul>
 * <p>
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不接触 ASM 类型（ASM 只存在于 {@code core.bytecode} 包内）。
 * <p>
 * <b>API对应：</b> {@code Object invoke(int index, Object instance, Object... arguments)}
 *
 * @author ZIJIDELU
 */
final class MethodByteCode implements MethodBodyWriter {

    /**
     * 目标类，用于类型检查和字节码生成。
     */
    private final Class<?> targetClass;

    /**
     * 方法标识列表，按索引顺序排列（{@code MethodGroup.methodAllList()}，索引从 0 连续递增）。
     */
    private final List<MethodIdentify> methodIdentifyList;

    /**
     * 创建通用方法字节码实现。
     *
     * @param targetClass        目标类
     * @param methodIdentifyList 方法标识列表
     */
    public MethodByteCode(Class<?> targetClass, List<MethodIdentify> methodIdentifyList) {
        this.targetClass = targetClass;
        this.methodIdentifyList = methodIdentifyList;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // ============================================================
        // 方法签名: Object invoke(int index, Object instance, Object... arguments)
        // 局部变量表布局:
        //   slot 0: this
        //   slot 1: int index
        //   slot 2: Object instance
        //   slot 3: Object[] arguments（varargs 编译为数组参数）
        //   slot 4: TargetClass castedInstance（临时槽位，避开 slot 3 的参数数组）
        // ============================================================

        // ============================================================
        // 步骤1: 预加载并强转 instance，放在 switch 外部只执行一次
        // ============================================================
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(4, targetClass);

        // ============================================================
        // 步骤2: 加载索引参数，准备进行 switch 分支选择
        // ============================================================
        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        // methodAllList 为空说明目标类没有可访问方法（生成器已在 doGenerate 中拦截，
        // 此处仅作防御），直接跳到 default 分支抛出非法索引异常
        if (!methodIdentifyList.isEmpty()) {
            e.tableSwitch(0, methodIdentifyList.size() - 1, defaultLabel, labels);
        } else {
            e.gotoLabel(defaultLabel);
        }

        // ============================================================
        // 步骤3: 为每个方法生成对应的 case 分支
        // ============================================================
        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            // 加载强转后的 instance
            e.load(4, targetClass);

            // 逐个加载参数：从 Object[] arguments 中读取并做拆箱 / 强转适配
            Class<?>[] paramTypes = method.getParameterTypes();
            for (int j = 0; j < paramTypes.length; j++) {
                e.load(3, Object[].class);
                e.pushInt(j);
                e.arrayLoad(Object.class);
                e.unboxOrCast(paramTypes[j]);
            }

            // 调用目标方法：按声明类 owner 选择调用指令，接口用 INVOKEINTERFACE，
            // 类方法（含 private，生成类与声明类是 nestmate）用 INVOKEVIRTUAL
            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);

            // void 方法返回 null，其余按返回类型装箱后返回
            if (method.getReturnType() == void.class) {
                e.pushNull();
            } else {
                e.box(method.getReturnType());
            }
            e.returnValue(Object.class);
        }

        // ============================================================
        // 步骤4: 处理 default 分支（索引越界）
        // 消息前缀复用 MessagePrefixes 常量，保证与 MethodHandle 路径一致
        // ============================================================
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);

        // 栈映射帧与 max 值由 ByteCodeSkeleton 的 ClassWriter（COMPUTE_FRAMES | COMPUTE_MAXS）统一计算
    }
}
