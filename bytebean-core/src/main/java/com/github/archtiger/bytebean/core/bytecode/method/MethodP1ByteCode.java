package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 单参数方法调用字节码实现，为 MethodInvoker 生成高性能单参数方法调用字节码。
 * <p>
 * 该类专门处理单参数方法的调用，通过 tableswitch 指令实现方法索引到方法调用的快速分发。
 * 相比通用 invoke 方法，避免了参数数组的创建开销。
 * <p>
 * 生成的字节码具有以下特点：
 * <ul>
 *   <li>在方法入口处一次性完成类型转换</li>
 *   <li>使用 tableswitch 实现 O(1) 索引到方法的映射</li>
 *   <li>对基本类型参数执行自动拆箱</li>
 *   <li>对基本类型返回值执行自动装箱</li>
 *   <li>{@code void} 方法返回 {@code null}</li>
 *   <li>索引越界或参数数量不匹配时抛出 IllegalArgumentException</li>
 * </ul>
 * <p>
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不接触 ASM 类型（ASM 只存在于 {@code core.bytecode} 包内）。
 * <p>
 * <b>API对应：</b> {@code Object invoke1(int index, Object instance, Object arg1)}
 *
 * @author ZIJIDELU
 */
final class MethodP1ByteCode implements MethodBodyWriter {

    /**
     * 目标类，用于类型检查和字节码生成。
     */
    private final Class<?> targetClass;

    /**
     * 单参方法标识列表，按索引顺序排列（{@code MethodGroup.method1List()}）。
     */
    private final List<MethodIdentify> methodIdentifyList;

    /**
     * 构造函数。
     *
     * @param targetClass        目标类
     * @param methodIdentifyList 单参方法标识列表
     */
    public MethodP1ByteCode(Class<?> targetClass, List<MethodIdentify> methodIdentifyList) {
        this.targetClass = targetClass;
        this.methodIdentifyList = methodIdentifyList;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // ============================================================
        // 方法签名: Object invoke1(int index, Object instance, Object arg1)
        // 局部变量表布局:
        //   slot 0: this
        //   slot 1: int index
        //   slot 2: Object instance
        //   slot 3: Object arg1
        //   slot 4: TargetClass castedInstance（临时槽位，避开 slot 3 的参数）
        // ============================================================

        // ============================================================
        // 步骤1: 预加载并强转 instance
        // ============================================================
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(4, targetClass);

        // ============================================================
        // 步骤2: 加载索引并构建 tableswitch
        // ============================================================
        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        if (!methodIdentifyList.isEmpty()) {
            e.tableSwitch(methodIdentifyList.get(0).index(),
                    methodIdentifyList.get(methodIdentifyList.size() - 1).index(), defaultLabel, labels);
        } else {
            e.gotoLabel(defaultLabel);
        }

        // ============================================================
        // 步骤3: 生成 case 逻辑
        // ============================================================
        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            // 防御性检查：method1List 按参数数量分桶，理论上只含单参方法
            if (method.getParameterCount() != 1) {
                e.gotoLabel(defaultLabel);
                continue;
            }

            Class<?> paramType = method.getParameterTypes()[0];

            // 直接从 slot 4 加载已强转的 instance
            e.load(4, targetClass);
            // 加载 arg1（slot 3），按形参类型拆箱或强转
            e.load(3, Object.class);
            e.unboxOrCast(paramType);

            // 调用目标方法：按声明类 owner 选择调用指令，接口用 INVOKEINTERFACE，
            // 类方法（含 private，生成类与声明类是 nestmate）用 INVOKEVIRTUAL
            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());

            // void 方法返回 null，其余按返回类型装箱后返回
            if (method.getReturnType() == void.class) {
                e.pushNull();
            } else {
                e.box(method.getReturnType());
            }
            e.returnValue(Object.class);
        }

        // ============================================================
        // 步骤4: 处理 default 分支（索引越界 / 参数数量不匹配）
        // ============================================================
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);

        // 栈映射帧与 max 值由 ByteCodeSkeleton 的 ClassWriter（COMPUTE_FRAMES | COMPUTE_MAXS）统一计算
    }
}
