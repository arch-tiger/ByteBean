package io.github.archtiger.bytebean.core.internal.bytecode;

import io.github.archtiger.bytebean.core.Internal;

/**
 * 生成类单个方法的方法体写入器。
 * 组件子包实现此接口，在 {@link #write(ByteCodeEmitter)} 中发出指令。
 * 只依赖 {@link ByteCodeEmitter}，不得出现 ASM 类型；方法结尾需自行发出返回或抛异常指令。
 */
@Internal
public interface MethodBodyWriter {

    /**
     * @param emitter 当前方法的指令写入器
     */
    void write(ByteCodeEmitter emitter);
}
