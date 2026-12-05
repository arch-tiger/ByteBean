package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 无参方法调用字节码实现，为 MethodInvoker 生成高性能无参方法调用字节码。
 * <p>
 * 该类专门处理无参数方法（如 getter、无参方法等）的调用，通过 tableswitch 指令
 * 实现方法索引到方法调用的快速分发。
 * <p>
 * 生成的字节码具有以下特点：
 * <ul>
 *   <li>在方法入口处一次性完成类型转换</li>
 *   <li>使用 tableswitch 实现 O(1) 索引到方法的映射</li>
 *   <li>对基本类型返回值执行自动装箱</li>
 *   <li>{@code void} 方法返回 {@code null}</li>
 *   <li>索引越界或参数数量不匹配时抛出 IllegalArgumentException</li>
 * </ul>
 * <p>
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不接触 ASM 类型（ASM 只存在于 {@code core.bytecode} 包内）。
 * <p>
 * <b>性能优化：</b>
 * 相比通用 invoke 方法，此实现避免了参数数组的创建和遍历。
 * <p>
 * <b>API对应：</b> {@code Object invoke(int index, Object instance)}
 *
 * @author ZIJIDELU
 */
final class MethodP0ByteCode implements MethodBodyWriter {

    /**
     * 目标类，用于类型检查和字节码生成。
     */
    private final Class<?> targetClass;

    /**
     * 无参方法标识列表，按索引顺序排列（{@code MethodGroup.method0List()}）。
     */
    private final List<MethodIdentify> methodIdentifyList;

    /**
     * 构造函数。
     *
     * @param targetClass        目标类
     * @param methodIdentifyList 无参方法标识列表
     */
    public MethodP0ByteCode(Class<?> targetClass, List<MethodIdentify> methodIdentifyList) {
        this.targetClass = targetClass;
        this.methodIdentifyList = methodIdentifyList;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // ============================================================
        // 方法签名: Object invoke(int index, Object instance)
        // 局部变量表布局:
        //   slot 0: this
        //   slot 1: int index
        //   slot 2: Object instance
        //   slot 3: TargetClass castedInstance
        // ============================================================

        // ============================================================
        // 步骤1: 预加载并强转 instance
        // ============================================================
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(3, targetClass);

        // ============================================================
        // 步骤2: 加载索引并构建 tableswitch
        // ============================================================
        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        // method0List 内的索引在全局索引空间中是连续区间（MethodGroup 按桶顺序连续分配），
        // 因此 low / high 直接取首尾元素的全局索引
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

            // 防御性检查：method0List 按参数数量分桶，理论上只含无参方法；
            // 若参数数量不符则跳到 default 分支，避免生成错误的调用指令
            if (method.getParameterCount() != 0) {
                e.gotoLabel(defaultLabel);
                continue;
            }

            // 直接从 slot 3 加载已强转的 instance，无需再次 CHECKCAST
            e.load(3, targetClass);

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
