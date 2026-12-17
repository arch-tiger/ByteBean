package io.github.archtiger.bytebean.core.internal.bytecode;

import io.github.archtiger.bytebean.core.Internal;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 生成类的骨架展开器：类声明、默认构造器、public 方法、私有静态异常工厂与最终字节数组。
 * 封装 ClassWriter，组件生成器只需给出类名、父类、接口、方法签名和 {@link MethodBodyWriter}，拿回 byte[]。
 * 版本 V17，flags public final，COMPUTE_FRAMES | COMPUTE_MAXS。
 */
@Internal
public final class ByteCodeSkeleton {

    /** 生成类内部的私有静态异常工厂方法名 */
    static final String INVALID_INDEX_FACTORY_NAME = "newInvalidIndexException";

    /** 异常工厂描述符：{@code (String prefix, int index) -> IllegalArgumentException} */
    static final String INVALID_INDEX_FACTORY_DESCRIPTOR = "(Ljava/lang/String;I)Ljava/lang/IllegalArgumentException;";

    private final ClassWriter classWriter;

    /** 生成类自身的内部名，供方法体写入器发出对自身静态方法的调用 */
    private final String selfInternalName;

    /** 生成类的父类内部名，构造器委托父类无参构造 */
    private final String superInternalName;

    /**
     * @param className  生成类全限定名
     * @param superclass 父类，必须有无参构造
     * @param interfaces 实现接口
     */
    public ByteCodeSkeleton(String className, Class<?> superclass, Class<?>... interfaces) {
        this.classWriter = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        this.selfInternalName = className.replace('.', '/');
        this.superInternalName = Type.getInternalName(superclass);
        String[] internalInterfaces = new String[interfaces.length];
        for (int i = 0; i < interfaces.length; i++) {
            internalInterfaces[i] = Type.getInternalName(interfaces[i]);
        }
        classWriter.visit(Opcodes.V17,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER,
                this.selfInternalName,
                null,
                this.superInternalName,
                internalInterfaces);
    }

    public void defineDefaultConstructor() {
        MethodVisitor init = classWriter.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, superInternalName, "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
    }

    /**
     * @param name           方法名
     * @param returnType     返回类型，{@code void.class} 表示无返回值
     * @param parameterTypes 参数类型，按声明顺序
     * @param body           方法体写入器
     */
    public void defineMethod(String name, Class<?> returnType, Class<?>[] parameterTypes, MethodBodyWriter body) {
        defineMethod(Opcodes.ACC_PUBLIC, name, returnType, parameterTypes, body);
    }

    /**
     * 定义生成类私有方法，供分片叶子调用。
     *
     * @param name           方法名
     * @param returnType     返回类型，{@code void.class} 表示无返回值
     * @param parameterTypes 参数类型，按声明顺序
     * @param body           方法体写入器
     */
    public void definePrivateMethod(String name, Class<?> returnType, Class<?>[] parameterTypes, MethodBodyWriter body) {
        defineMethod(Opcodes.ACC_PRIVATE, name, returnType, parameterTypes, body);
    }

    private void defineMethod(int access, String name, Class<?> returnType, Class<?>[] parameterTypes,
                              MethodBodyWriter body) {
        MethodVisitor mv = classWriter.visitMethod(access, name,
                descriptor(returnType, parameterTypes), null, null);
        mv.visitCode();
        body.write(new AsmEmitter(mv, selfInternalName));
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }

    /**
     * 定义生成类内部的私有静态异常工厂，供 {@link ByteCodeEmitter#throwInvalidIndexViaFactory(String)} 调用。
     * <p>
     * 各兜底分支共用同一份异常构造实现，调用点只需 7~8 字节（常量池下标超过 255 时 LDC 升为 LDC_W）；
     * 生成类中只要有方法使用 {@code throwInvalidIndexViaFactory}，就必须先调用本方法。
     */
    public void defineInvalidIndexFactory() {
        MethodVisitor mv = classWriter.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC,
                INVALID_INDEX_FACTORY_NAME, INVALID_INDEX_FACTORY_DESCRIPTOR, null, null);
        mv.visitCode();
        new AsmEmitter(mv, selfInternalName).writeInvalidIndexFactoryBody();
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }

    /**
     * @return class 文件字节内容
     */
    public byte[] toBytes() {
        classWriter.visitEnd();
        return classWriter.toByteArray();
    }

    private static String descriptor(Class<?> returnType, Class<?>... parameterTypes) {
        StringBuilder sb = new StringBuilder("(");
        for (Class<?> parameterType : parameterTypes) {
            sb.append(Type.getDescriptor(parameterType));
        }
        return sb.append(')').append(Type.getDescriptor(returnType)).toString();
    }
}
