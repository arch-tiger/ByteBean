package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.utils.AsmUtil;
import net.bytebuddy.dynamic.scaffold.InstrumentedType;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.utility.nullability.NeverNull;
import net.bytebuddy.implementation.bytecode.ByteCodeAppender;
import net.bytebuddy.jar.asm.Label;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 单基本类型参数方法调用字节码实现，为MethodInvoker生成无装箱开销的单参数方法调用字节码。
 * <p>
 * 该类专门处理第一个参数为基本类型（如int、long等）的方法调用，直接接收基本类型值，
 * 避免了装箱拆箱的性能损耗。
 * <p>
 * 生成的字节码具有以下特点：
 * <ul>
 *   <li>在方法入口处一次性完成类型转换</li>
 *   <li>使用tableswitch实现O(1)索引到方法的映射</li>
 *   <li>直接使用基本类型参数</li>
 *   <li>对基本类型返回值执行自动装箱</li>
 *   <li>类型不匹配时跳转到default分支</li>
 *   <li>索引越界时抛出IllegalArgumentException</li>
 * </ul>
 * <p>
 * <b>性能优化：</b>
 * 相比引用类型参数方法，此实现避免了拆箱开销，性能提升约25%。

 * <p>
 * <b>API对应：</b> {@code Object invoke<Primitive>1(int index, Object instance, <primitive> arg)}
 * </p>
 *
 * @author ZIJIDELU
 */
public final class MethodPrimitiveP1ByteCode implements Implementation {

    /**
     * 目标类，用于类型检查和字节码生成。
     */
    private final Class<?> targetClass;

    /**
     * 方法标识列表，按索引顺序排列。
     */
    private final List<MethodIdentify> identifyMethodList;

    /**
     * 基本类型，只调用第一个参数为此类型的方法。
     */
    private final Class<?> primitiveType;

    /**
     * 构造函数。
     *
     * @param targetClass        目标类
     * @param identifyMethodList 方法标识列表
     * @param primitiveType      基本类型（如int.class、long.class等）
     */
    public MethodPrimitiveP1ByteCode(Class<?> targetClass, List<MethodIdentify> identifyMethodList, Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.identifyMethodList = identifyMethodList;
        this.primitiveType = primitiveType;
    }

    @Override
    @NeverNull
    public ByteCodeAppender appender(@NeverNull Target implementationTarget) {
        return (mv, ctx, md) -> {
            String owner = Type.getInternalName(targetClass);

            // ============================================================
            // 1. 计算 Slot 分配
            // ============================================================
            // Slot 0=this, 1=index, 2=instance
            // Slot 3 是基本类型参数。
            // long/double 占 2 个 slot，其他占 1 个
            int valueSlotSize = (primitiveType == long.class || primitiveType == double.class) ? 2 : 1;
            // castedInstance 紧跟在 value 之后
            int castedInstanceSlot = 3 + valueSlotSize;

            // ============================================================
            // 2. 预加载并强转 Instance
            // ============================================================
            mv.visitVarInsn(Opcodes.ALOAD, 2); // 加载 Object instance
            mv.visitTypeInsn(Opcodes.CHECKCAST, owner);
            mv.visitVarInsn(Opcodes.ASTORE, castedInstanceSlot); // 存入计算好的 Slot

            // ============================================================
            // 3. 加载 Index 并初始化 Switch
            // ============================================================
            mv.visitVarInsn(Opcodes.ILOAD, 1);

            Label defaultLabel = new Label();
            Label[] labels = new Label[identifyMethodList.size()];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = new Label();
            }

            if (!identifyMethodList.isEmpty()) {
                mv.visitTableSwitchInsn(identifyMethodList.get(0).index(), identifyMethodList.get(identifyMethodList.size() - 1).index(), defaultLabel, labels);
            } else {
                mv.visitJumpInsn(Opcodes.GOTO, defaultLabel);
            }

            // ============================================================
            // 4. 生成 Case 分支
            // ============================================================
            for (int i = 0; i < identifyMethodList.size(); i++) {
                // 先从 MethodIdentify 取得 MethodAccess，再读取底层反射方法。
                Method method = identifyMethodList.get(i).access().method();
                mv.visitLabel(labels[i]);

                // 【必须保留】防御性检查
                // 基本类型指令（如 ILOAD, LLOAD）如果类型不匹配，会导致 VerifyError 或更严重的 JVM 行为
                Class<?>[] paramTypes = method.getParameterTypes();
                if (paramTypes.length != 1 || paramTypes[0] != primitiveType) {
                    mv.visitJumpInsn(Opcodes.GOTO, defaultLabel);
                    continue; // 跳过生成，直接进入下一个 Case
                }

                // A. 加载强转后的 Target Instance
                mv.visitVarInsn(Opcodes.ALOAD, castedInstanceSlot);

                // B. 加载基本类型参数 (固定在 Slot 3)
                mv.visitVarInsn(AsmUtil.getLoadOpcode(primitiveType), 3);

                // C. 调用方法
                mv.visitMethodInsn(
                        Opcodes.INVOKEVIRTUAL,
                        owner,
                        method.getName(),
                        Type.getMethodDescriptor(method),
                        false
                );

                // D. 处理返回值
                if (method.getReturnType() == void.class) {
                    mv.visitInsn(Opcodes.ACONST_NULL);
                } else {
                    AsmUtil.boxIfNeeded(mv, method.getReturnType());
                }

                mv.visitInsn(Opcodes.ARETURN);
            }

            // ============================================================
            // 5. Default 分支
            // ============================================================
            mv.visitLabel(defaultLabel);
            // ASM 自动计算模式下，不需要手动插入 visitFrame
            AsmUtil.throwIAEForMethod(mv);

            // ============================================================
            // 6. 返回 ZERO，由 ASM 自动计算
            // ============================================================
            // 因为存在 GOTO default 的分支，手动计算 maxStack 非常麻烦且易错。
            // COMPUTE_MAXS (由 Size.ZERO 触发) 是处理这种控制流的最优解。
            return ByteCodeAppender.Size.ZERO;
        };
    }

    @Override
    @NeverNull
    public InstrumentedType prepare(@NeverNull InstrumentedType instrumentedType) {
        return instrumentedType;
    }
}
