package io.github.archtiger.bytebean.core.internal.bytecode;

import io.github.archtiger.bytebean.core.Internal;
import org.objectweb.asm.Label;

/**
 * 字节码分支标记（跳转目标）。
 * 对子包暴露为不透明句柄，确保 ASM 不会出现在对外 API 签名中。
 */
@Internal
public final class ByteCodeLabel {

    final Label label;

    ByteCodeLabel(Label label) {
        this.label = label;
    }
}
