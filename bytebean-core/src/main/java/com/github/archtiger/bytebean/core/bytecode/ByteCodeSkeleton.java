package com.github.archtiger.bytebean.core.bytecode;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 生成类的骨架展开器：类声明、默认构造器、public 方法与最终字节数组。
 * <p>
 * 目的同样是把 ASM 收在 {@code core.bytecode} 包内——组件生成器只需给出类名、接口、
 * 方法签名（用 {@link Class} 表达）和 {@link MethodBodyWriter}，拿回 {@code byte[]}，
 * 不必接触 {@code ClassWriter} 与描述符拼接。
 * <p>
 * 固定约定（当前三个组件生成器的共同形态）：
 * <ul>
 *   <li>版本 {@code V17}，flags 为 {@code public final}，父类 {@code java.lang.Object}；</li>
 *   <li>方法一律 {@code public}，无泛型签名与异常表；</li>
 *   <li>{@code COMPUTE_FRAMES | COMPUTE_MAXS}：栈映射帧与 maxStack/maxLocals 由 ASM 计算，
 *       方法体写入方不需要发 {@code visitMaxs} 的真实值；</li>
 *   <li>只产出字节码，不负责加载：类定义仍由各组件生成器走
 *       {@code MethodHandles.Lookup#defineHiddenClass}。</li>
 * </ul>
 *
 * @author archtiger
 */
public final class ByteCodeSkeleton {

    /**
     * 底层类写入器，构造后处于 {@code visit(class)} 状态，方法依次追加。
     */
    private final ClassWriter classWriter;

    /**
     * 展开类声明。
     *
     * @param className  类全限定名（点分），内部转 ASM 内部名；隐藏类定义时该名仅作占位
     * @param interfaces 需要实现的接口，按声明顺序写入
     * @throws NullPointerException 参数为 null
     */
    public ByteCodeSkeleton(String className, Class<?>... interfaces) {
        // COMPUTE_FRAMES 需要按类型层级计算公共父类，这里所有生成类都直接继承 Object，
        // 不涉及跨 ClassLoader 的公共父类推导，因此使用默认 getCommonSuperClass 实现即可
        this.classWriter = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        String[] internalInterfaces = new String[interfaces.length];
        for (int i = 0; i < interfaces.length; i++) {
            internalInterfaces[i] = Type.getInternalName(interfaces[i]);
        }
        classWriter.visit(Opcodes.V17,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER,
                className.replace('.', '/'),
                null,
                "java/lang/Object",
                internalInterfaces);
    }

    /**
     * 展开一个无参构造器，等价于 {@code public Xxx() { super(); }}。
     * <p>
     * 生成类需要被 {@code newInstance()} 实例化，因此显式发出，不依赖 ASM 默认行为。
     */
    public void defineDefaultConstructor() {
        MethodVisitor init = classWriter.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0); // 真实 max 值由 COMPUTE_MAXS 覆盖，此处参数无意义
        init.visitEnd();
    }

    /**
     * 展开一个 public 方法：写入签名，委托 {@code body} 写方法体，并完成收尾。
     *
     * @param name           方法名
     * @param returnType     返回类型，{@code void.class} 表示无返回值
     * @param parameterTypes 参数类型，按声明顺序
     * @param body           方法体写入器，只负责发指令，不负责 {@code visitMaxs/visitEnd}
     * @throws NullPointerException 参数为 null
     */
    public void defineMethod(String name, Class<?> returnType, Class<?>[] parameterTypes, MethodBodyWriter body) {
        MethodVisitor mv = classWriter.visitMethod(Opcodes.ACC_PUBLIC, name,
                descriptor(returnType, parameterTypes), null, null);
        mv.visitCode();
        body.write(new AsmEmitter(mv));
        mv.visitMaxs(0, 0); // 真实 max 值由 COMPUTE_MAXS 覆盖，此处参数无意义
        mv.visitEnd();
    }

    /**
     * 结束类展开并返回完整字节码。
     * <p>
     * 调用后本骨架不应再追加任何成员；ASM 会在此处做指令与栈校验，校验失败抛
     * {@link RuntimeException}，由各组件生成器捕获后降级为 VarHandle 路径。
     *
     * @return class 文件字节内容
     */
    public byte[] toBytes() {
        classWriter.visitEnd();
        return classWriter.toByteArray();
    }

    /**
     * 由返回值与参数类型拼接 ASM 方法描述符。
     * <p>
     * 官方 ASM 的 {@code Type.getMethodDescriptor} 只接受 {@code Type} 参数，
     * 这里直接基于 {@code Class} 拼接，避免逐个 {@code Type.getType} 转换。
     *
     * @param returnType     返回值类型
     * @param parameterTypes 参数类型列表
     * @return ASM 方法描述符，如 {@code (ILjava/lang/Object;)Ljava/lang/Object;}
     */
    private static String descriptor(Class<?> returnType, Class<?>... parameterTypes) {
        StringBuilder sb = new StringBuilder("(");
        for (Class<?> parameterType : parameterTypes) {
            sb.append(Type.getDescriptor(parameterType));
        }
        return sb.append(')').append(Type.getDescriptor(returnType)).toString();
    }
}
