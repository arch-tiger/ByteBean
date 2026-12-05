package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 基本类型返回方法调用字节码实现，为 MethodInvoker 生成无装箱开销的方法调用字节码。
 * <p>
 * 该类专门处理返回基本类型的方法调用，直接返回基本类型值，避免了装箱拆箱的性能损耗。
 * <p>
 * 生成的字节码具有以下特点：
 * <ul>
 *   <li>在方法入口处一次性完成类型转换</li>
 *   <li>使用 tableswitch 实现 O(1) 索引到方法的映射</li>
 *   <li>对基本类型参数执行自动拆箱</li>
 *   <li>直接返回基本类型值（使用 IRETURN、LRETURN 等指令）</li>
 *   <li>返回类型不匹配时跳转到 default 分支</li>
 *   <li>索引越界时抛出 IllegalArgumentException</li>
 * </ul>
 * <p>
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不接触 ASM 类型（ASM 只存在于 {@code core.bytecode} 包内）。
 * <p>
 * <b>API对应：</b> {@code <primitive> <primitive>Invoke(int index, Object instance, Object... arguments)}
 *
 * @author ZIJIDELU
 */
final class PrimitiveMethodByteCode implements MethodBodyWriter {

    /**
     * 目标类，用于类型检查和字节码生成。
     */
    private final Class<?> targetClass;

    /**
     * 方法标识列表，按索引顺序排列（{@code MethodGroup.methodAllList()}，索引从 0 连续递增）。
     */
    private final List<MethodIdentify> identifyMethodList;

    /**
     * 基本类型，只调用返回此类型的方法。
     */
    private final Class<?> primitiveType;

    /**
     * 构造函数。
     *
     * @param targetClass        目标类
     * @param identifyMethodList 方法标识列表
     * @param primitiveType      基本类型（如 int.class、long.class 等）
     */
    public PrimitiveMethodByteCode(Class<?> targetClass, List<MethodIdentify> identifyMethodList, Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.identifyMethodList = identifyMethodList;
        this.primitiveType = primitiveType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // ============================================================
        // 方法签名: <primitive> <primitive>Invoke(int index, Object instance, Object... arguments)
        // 局部变量表布局:
        //   slot 0: this
        //   slot 1: int index
        //   slot 2: Object instance
        //   slot 3: Object[] arguments（varargs 编译为数组参数）
        //   slot 4: TargetClass castedInstance（临时槽位，避开 slot 3 的参数数组）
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
        ByteCodeLabel[] labels = new ByteCodeLabel[identifyMethodList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        if (!identifyMethodList.isEmpty()) {
            e.tableSwitch(0, identifyMethodList.size() - 1, defaultLabel, labels);
        } else {
            e.gotoLabel(defaultLabel);
        }

        // ============================================================
        // 步骤3: 生成 case 分支
        // ============================================================
        for (int i = 0; i < identifyMethodList.size(); i++) {
            Method method = identifyMethodList.get(i).access().method();
            e.mark(labels[i]);

            // 防御性检查：只处理返回值类型匹配的方法，其余跳到 default 分支，
            // 避免用错误的返回指令（如 IRETURN 返回 long 值）导致 VerifyError
            if (method.getReturnType() != primitiveType) {
                e.gotoLabel(defaultLabel);
                continue;
            }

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

            // 根据基本类型返回对应的 RETURN 指令（避免装箱）
            e.returnValue(primitiveType);
        }

        // ============================================================
        // 步骤4: 处理 default 分支（索引越界 / 返回类型不匹配）
        // ============================================================
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);

        // 栈映射帧与 max 值由 ByteCodeSkeleton 的 ClassWriter（COMPUTE_FRAMES | COMPUTE_MAXS）统一计算
    }
}
