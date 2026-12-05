package com.github.archtiger.bytebean.core.bytecode;

/**
 * 生成类单个方法的方法体写入器。
 * <p>
 * 各组件子包（{@code bytecode.field} 等）为实现方：一个实现对应一个生成方法，持有该方法的
 * 生成期元数据（目标类、字段/方法列表、目标基本类型等），在 {@link #write(ByteCodeEmitter)}
 * 中把索引到具体成员的访问展开成指令。
 * <p>
 * 约束：
 * <ul>
 *   <li>只依赖 {@link ByteCodeEmitter}，不得出现 ASM 类型，使 ASM 实现细节可整体替换；</li>
 *   <li>实现必须无状态或每次生成新建实例，禁止复用同一实例写多个方法；</li>
 *   <li>方法结尾需自行发出返回或抛异常指令，{@code visitMaxs / visitEnd} 由
 *       {@link ByteCodeSkeleton} 统一处理。</li>
 * </ul>
 *
 * @author archtiger
 */
public interface MethodBodyWriter {

    /**
     * 向方法体写入指令。
     *
     * @param emitter 当前方法的指令写入器，指令按调用顺序原样发出
     */
    void write(ByteCodeEmitter emitter);
}
