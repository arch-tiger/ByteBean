package com.github.archtiger.bytebean.core.bytecode.field;

import org.objectweb.asm.MethodVisitor;

/**
 * 方法体字节码写入器。
 * <p>
 * 替代 ByteBuddy 的 {@code Implementation}/{@code ByteCodeAppender} 接口：
 * 生成器负责类骨架（类声明、默认构造器、方法签名），方法体指令由各实现类写入传入的 {@link MethodVisitor}。
 * <p>
 * 封装约束：本接口为包私有，与 {@link FieldByteCodeInvokerGenerator}、{@link AsmWriteUtil} 同包，
 * 目的是把 ASM 类型完全限制在 {@code bytecode.field} 子包内，不让其出现在任何对外 API 签名中；
 * ASM 依赖经 shade relocation 内嵌为私有命名空间，包私有 + relocation 双重隔离。
 * 每个组件（field / method / constructor）的字节码管线各自成包、自成闭环，跨包只暴露生成器。
 * <p>
 * 约束：实现只需发出指令，不需要调用 {@code visitMaxs}/{@code visitEnd}，
 * 栈映射帧与 max 值由生成器的 {@code ClassWriter}（COMPUTE_FRAMES | COMPUTE_MAXS）统一计算；
 * 发出指令前须保证栈为空（与骨架生成的默认构造器等方法互不干扰）。
 *
 * @author archtiger
 */
@FunctionalInterface
interface MethodBodyWriter {

    /**
     * 向方法访问器写入完整方法体指令。
     *
     * @param mv 目标方法的 ASM 方法访问器，由生成器创建并负责收尾
     */
    void write(MethodVisitor mv);
}
