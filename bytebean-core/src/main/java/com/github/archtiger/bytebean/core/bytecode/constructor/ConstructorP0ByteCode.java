package com.github.archtiger.bytebean.core.bytecode.constructor;

import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.utils.AsmUtil;
import net.bytebuddy.dynamic.scaffold.InstrumentedType;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.utility.nullability.NeverNull;
import net.bytebuddy.implementation.bytecode.ByteCodeAppender;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 无参构造器字节码实现，为ConstructorInvoker生成极致优化的无参构造器调用字节码。
 * <p>
 * 该类专门处理无参构造器的调用，生成最简洁高效的字节码序列。
 * <p>
 * 生成的字节码指令序列：
 * <ol>
 *   <li>NEW - 分配对象内存</li>
 *   <li>DUP - 复制引用（一份用于初始化，一份用于返回）</li>
 *   <li>INVOKESPECIAL - 调用&lt;init&gt;方法进行初始化</li>
 *   <li>ARETURN - 返回实例</li>
 * </ol>
 * <p>
 * <b>性能优化：</b>
 * 相比通用构造器调用，此实现避免了参数数组的创建、索引检查等开销，
 * 是最快的构造器调用方式。
 * <p>
 * <b>API对应：</b> {@code Object newInstance()}
 *
 * @author ZIJIDELU
 */
public final class ConstructorP0ByteCode implements Implementation {

    /**
     * 目标类，用于字节码生成。
     */
    private final Class<?> targetClass;

    /**
     * 目标类的构造器元数据列表（索引 0 构造器决定无参 newInstance() 的实际行为）。
     */
    private final List<ConstructorAccessMeta> constructors;

    /**
     * 构造函数。
     *
     * @param targetClass  目标类
     * @param constructors 目标类构造器元数据列表
     */
    public ConstructorP0ByteCode(Class<?> targetClass, List<ConstructorAccessMeta> constructors) {
        this.targetClass = targetClass;
        this.constructors = constructors;
    }

    @Override
    @NeverNull
    public ByteCodeAppender appender(@NeverNull Target implementationTarget) {
        return (mv, ctx, md) -> {
            String owner = Type.getInternalName(targetClass);

            // 索引 0 构造器即 newInstance() 按排序约定要调用的构造器（公共约定 1）。
            // 若无参构造器不存在（索引 0 为有参构造器），原实现硬编码 INVOKESPECIAL <init>()V，
            // 运行时抛 NoSuchMethodError（Error），违反接口 Javadoc 的 RuntimeException 契约。
            // 改为生成与 JDK 原生反射一致的 IllegalArgumentException("wrong number of arguments: 0 expected: N")。
            Constructor<?> firstConstructor = constructors.get(0).constructor();
            int expected = firstConstructor.getParameterCount();
            if (expected != 0) {
                // 压入实际参数个数 0（newInstance() 不接收任何参数），生成抛 IAE 的字节码
                mv.visitInsn(Opcodes.ICONST_0);
                AsmUtil.throwIAEForArgumentCount(mv, expected);
                return ByteCodeAppender.Size.ZERO;
            }

            // ============================================================
            // 步骤1: 在堆上创建新对象
            // 栈状态: [未初始化的对象引用]
            // ============================================================
            mv.visitTypeInsn(Opcodes.NEW, owner);

            // ============================================================
            // 步骤2: 复制栈顶引用
            // 栈状态: [未初始化的对象引用, 未初始化的对象引用]
            //
            // 为什么需要 DUP:
            //   下一步的 INVOKESPECIAL 指令会消费掉栈顶的一个引用用于初始化。
            //   如果不复制，栈就空了，最后就没有对象可以返回。
            //   DUP 之后，一个引用传给构造器，另一个引用留在栈顶用于 ARETURN。
            // ============================================================
            mv.visitInsn(Opcodes.DUP);

            // ============================================================
            // 步骤3: 调用无参构造函数 <init>
            // 栈状态: [未初始化对象引用, 未初始化对象引用]
            // NEW + DUP 产生两个引用：INVOKESPECIAL 消耗栈顶那个完成初始化，
            // 另一个留给 ARETURN 返回。
            // ============================================================
            mv.visitMethodInsn(Opcodes.INVOKESPECIAL, owner, "<init>", "()V", false);

            // ============================================================
            // 步骤4: 返回对象
            // 栈状态: [初始化完成的对象引用]
            // ============================================================
            mv.visitInsn(Opcodes.ARETURN);

            // ============================================================
            // 极致优化: 返回 Size.ZERO
            // MaxStack = 2 (NEW + DUP = 2 个引用)
            // MaxLocals = 1 (仅 this)
            // ByteBuddy 会自动计算并填入这些常量，无需手动维护。
            // ============================================================
            return ByteCodeAppender.Size.ZERO;
        };
    }

    @Override
    @NeverNull
    public InstrumentedType prepare(@NeverNull InstrumentedType instrumentedType) {
        return instrumentedType;
    }
}
