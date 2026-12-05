package com.github.archtiger.bytebean.core.bytecode.constructor;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;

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
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不接触 ASM 类型（迁移到官方 ASM 管线时的改动点）。
 * <p>
 * <b>性能优化：</b>
 * 相比通用构造器调用，此实现避免了参数数组的创建、索引检查等开销，
 * 是最快的构造器调用方式。
 * <p>
 * <b>API对应：</b> {@code Object newInstance()}
 *
 * @author ZIJIDELU
 */
final class ConstructorP0ByteCode implements MethodBodyWriter {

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
    public void write(ByteCodeEmitter e) {
        // 索引 0 构造器即 newInstance() 按排序约定要调用的构造器（公共约定 1）。
        // 若无参构造器不存在（索引 0 为有参构造器），原实现硬编码 INVOKESPECIAL <init>()V，
        // 运行时抛 NoSuchMethodError（Error），违反接口 Javadoc 的 RuntimeException 契约。
        // 改为生成与 JDK 原生反射一致的 IllegalArgumentException("wrong number of arguments: 0 expected: N")。
        Constructor<?> firstConstructor = constructors.get(0).constructor();
        int expected = firstConstructor.getParameterCount();
        if (expected != 0) {
            // 压入实际参数个数 0（newInstance() 不接收任何参数），生成抛 IAE 的字节码
            e.pushInt(0);
            e.throwArgumentCountMismatch(expected);
            return;
        }

        // ============================================================
        // 步骤1: 在堆上创建新对象
        // 栈状态: [未初始化的对象引用]
        // ============================================================
        e.newObject(targetClass);

        // ============================================================
        // 步骤2: 复制栈顶引用
        // 栈状态: [未初始化的对象引用, 未初始化的对象引用]
        //
        // 为什么需要 DUP:
        //   下一步的 INVOKESPECIAL 指令会消费掉栈顶的一个引用用于初始化。
        //   如果不复制，栈就空了，最后就没有对象可以返回。
        //   DUP 之后，一个引用传给构造器，另一个引用留在栈顶用于 ARETURN。
        // ============================================================
        e.dup();

        // ============================================================
        // 步骤3: 调用无参构造函数 <init>
        // 栈状态: [未初始化对象引用, 未初始化对象引用]
        // ============================================================
        e.invokeConstructor(targetClass);

        // ============================================================
        // 步骤4: 返回对象
        // 栈状态: [初始化完成的对象引用]
        // ============================================================
        e.returnValue(Object.class);

        // 栈映射帧与 max 值由 ByteCodeSkeleton 的 ClassWriter（COMPUTE_FRAMES | COMPUTE_MAXS）统一计算
    }
}
