package com.github.archtiger.bytebean.core.bytecode.constructor;

import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.utils.AsmUtil;
import net.bytebuddy.dynamic.scaffold.InstrumentedType;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.implementation.bytecode.ByteCodeAppender;
import net.bytebuddy.jar.asm.Label;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;
import net.bytebuddy.utility.nullability.NeverNull;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 构造器访问实现类
 * <p>
 * 实现 {@link com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker#newInstance(int, Object...)} 方法
 * 使用 tableswitch 指令实现高效的构造器调用
 * 支持自动拆装箱功能
 *
 * @author ZIJIDELU
 */
public final class ConstructorByteCode implements Implementation {
    private final Class<?> targetClass;
    private final List<ConstructorAccessMeta> constructors;

    /**
     * 创建构造器字节码实现
     *
     * @param targetClass  目标类
     * @param constructors 构造器访问元数据列表
     */
    public ConstructorByteCode(Class<?> targetClass, List<ConstructorAccessMeta> constructors) {
        this.targetClass = targetClass;
        this.constructors = constructors;
    }

    @Override
    @NeverNull
    public ByteCodeAppender appender(@NeverNull Target implementationTarget) {
        return (mv, ctx, md) -> {
            String owner = Type.getInternalName(targetClass);

            // ============================================================
            // 方法签名: Object newInstance(int index, Object... args)
            // 局部变量表布局:
            //   slot 0: this
            //   slot 1: int index
            //   slot 2: Object[] args
            // ============================================================

            // ============================================================
            // 步骤1: 加载索引参数，准备进行 switch 分支选择
            // ============================================================
            mv.visitVarInsn(Opcodes.ILOAD, 1);

            Label defaultLabel = new Label();
            Label[] labels = new Label[constructors.size()];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = new Label();
            }

            // ============================================================
            // 步骤2: 生成 tableswitch 指令
            // ============================================================
            mv.visitTableSwitchInsn(0, constructors.size() - 1, defaultLabel, labels);

            // ============================================================
            // 步骤3: 为每个构造器生成对应的 case 分支
            // ============================================================
            for (int i = 0; i < constructors.size(); i++) {
                Constructor<?> constructor = constructors.get(i).constructor();
                mv.visitLabel(labels[i]);

                // ========================================================
                // 步骤3.2: 在堆上分配新对象
                // ========================================================
                // NEW 指令: 在堆上分配一个新对象，类型为 owner（目标类）
                mv.visitTypeInsn(Opcodes.NEW, owner);
                // DUP 指令: 复制栈顶的对象引用
                // 结果栈上有两个对象引用：一个用于调用 <init>，一个用于返回
                mv.visitInsn(Opcodes.DUP);

                // ========================================================
                // 步骤3.3: 加载构造器参数并自动拆箱
                // ========================================================
                Class<?>[] paramTypes = constructor.getParameterTypes();

                // 步骤3.1: 校验参数数量（对齐 JDK 原生反射的 IllegalArgumentException）。
                // 原实现不校验 args 长度：少传时 AALOAD 越界抛 ArrayIndexOutOfBoundsException，
                // 多传时静默忽略多余参数并实例化成功（违反参数数量不符必须拦截的契约）。
                // 这里只在数量不符时抛 IAE；数量一致时无额外分配，仅两条指令的比较开销。
                // 无参构造器跳过校验（EB-014 契约：无参构造器不读取 args，args 为 null 也应调用成功）。
                if (paramTypes.length > 0) {
                    Label argCountOk = new Label();
                    mv.visitVarInsn(Opcodes.ALOAD, 2);
                    mv.visitInsn(Opcodes.ARRAYLENGTH);
                    pushIntConst(mv, paramTypes.length);
                    mv.visitJumpInsn(Opcodes.IF_ICMPEQ, argCountOk);
                    mv.visitVarInsn(Opcodes.ALOAD, 2);
                    mv.visitInsn(Opcodes.ARRAYLENGTH);
                    AsmUtil.throwIAEForArgumentCount(mv, paramTypes.length);
                    mv.visitLabel(argCountOk);
                }

                for (int j = 0; j < paramTypes.length; j++) {
                    // 加载 Object[] args
                    mv.visitVarInsn(Opcodes.ALOAD, 2);
                    // 加载数组索引 j
                    switch (j) {
                        case 0 -> mv.visitInsn(Opcodes.ICONST_0);
                        case 1 -> mv.visitInsn(Opcodes.ICONST_1);
                        case 2 -> mv.visitInsn(Opcodes.ICONST_2);
                        case 3 -> mv.visitInsn(Opcodes.ICONST_3);
                        case 4 -> mv.visitInsn(Opcodes.ICONST_4);
                        case 5 -> mv.visitInsn(Opcodes.ICONST_5);
                        default -> mv.visitIntInsn(Opcodes.BIPUSH, j);
                    }
                    // AALOAD: 从数组中加载元素 args[j]
                    mv.visitInsn(Opcodes.AALOAD);
                    // 自动拆箱或类型转换
                    AsmUtil.unboxOrCast(mv, paramTypes[j]);
                }

                // ========================================================
                // 步骤3.4: 调用构造器 <init>
                // ========================================================
                // INVOKESPECIAL 指令: 调用构造器方法
                mv.visitMethodInsn(
                        Opcodes.INVOKESPECIAL,
                        owner,
                        "<init>",
                        Type.getConstructorDescriptor(constructor),
                        false
                );

                // ========================================================
                // 步骤3.5: 返回新创建的实例
                // ========================================================
                // ARETURN 指令: 从操作数栈顶弹出引用并返回
                mv.visitInsn(Opcodes.ARETURN);
            }

            // ============================================================
            // 步骤4: 处理 default 分支（索引越界）
            // ============================================================
            mv.visitLabel(defaultLabel);

            // 抛出 IllegalArgumentException 异常
            AsmUtil.throwIAEForConstructor(mv);

            // ============================================================
            // 返回 Size.ZERO，由 ByteBuddy 自动计算栈和局部变量大小
            // ============================================================
            return ByteCodeAppender.Size.ZERO;
        };
    }

    /**
     * 向操作数栈压入 int 常量，按值大小选用最省字节的指令。
     * <p>
     * 用于参数数量校验时压入构造器期望的参数个数（构造器参数最多 255 个，BIPUSH 足够；
     * 保留 SIPUSH 分支以支持未来扩展）。
     *
     * @param mv    方法访问器
     * @param value 要压入的 int 常量
     */
    private static void pushIntConst(net.bytebuddy.jar.asm.MethodVisitor mv, int value) {
        if (value >= 0 && value <= 5) {
            mv.visitInsn(Opcodes.ICONST_0 + value);
        } else if (value <= Byte.MAX_VALUE) {
            mv.visitIntInsn(Opcodes.BIPUSH, value);
        } else {
            mv.visitIntInsn(Opcodes.SIPUSH, value);
        }
    }

    @Override
    @NeverNull
    public InstrumentedType prepare(@NeverNull InstrumentedType instrumentedType) {
        return instrumentedType;
    }
}
