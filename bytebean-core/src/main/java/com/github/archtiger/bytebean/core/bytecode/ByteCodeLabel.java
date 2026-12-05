package com.github.archtiger.bytebean.core.bytecode;

import org.objectweb.asm.Label;

/**
 * 字节码分支标记（跳转目标）。
 * <p>
 * 对 {@code bytecode.field} / {@code bytecode.method} / {@code bytecode.constructor} 等子包暴露为
 * 不透明句柄：方法体写入器只能创建、打点和引用它，无法触碰底层 ASM 类型，
 * 因此 ASM 不会出现在任何对外 API 签名中。
 * <p>
 * 约束：同一实例只能打点一次（ASM Label 语义），且只能在创建它的 {@link ByteCodeEmitter} 上使用。
 *
 * @author archtiger
 */
public final class ByteCodeLabel {

    /**
     * 底层 ASM 标签。包私有字段，对外不可见；relocation 后实际类型为 shaded Label，
     * 仅由同包的 {@link AsmEmitter} 读写。
     */
    final Label label;

    /**
     * 由 {@link AsmEmitter} 创建，子包无法直接实例化，确保标签与写入器一一对应。
     *
     * @param label 底层 ASM 标签，非 null
     */
    ByteCodeLabel(Label label) {
        this.label = label;
    }
}
