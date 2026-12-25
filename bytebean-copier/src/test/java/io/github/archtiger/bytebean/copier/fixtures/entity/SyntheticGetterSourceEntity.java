package io.github.archtiger.bytebean.copier.fixtures.entity;

import java.lang.invoke.MethodHandles;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * synthetic getter 来源夹具工厂：加载仅含 public synthetic 无参 getToken() 的类。
 * <p>
 * javac 源码无法直接声明 synthetic 方法，故用 ASM 运行时生成类字节，
 * 确保该入口只能靠 synthetic 放开规则进入复制。
 */
public final class SyntheticGetterSourceEntity {

    private static final String GENERATED_CLASS_NAME =
            "io.github.archtiger.bytebean.copier.fixtures.entity.SyntheticGetterTokenEntity";

    private static final Class<?> GENERATED_TYPE = defineType();

    private SyntheticGetterSourceEntity() {
    }

    /**
     * 取得生成的来源类型。
     *
     * @return 仅含 synthetic getter 的类对象
     */
    public static Class<?> entityType() {
        return GENERATED_TYPE;
    }

    /**
     * 创建来源实例。
     *
     * @param token synthetic getter 返回值
     * @return 生成的来源实例
     */
    public static Object newInstance(String token) {
        try {
            return GENERATED_TYPE.getDeclaredConstructor(String.class).newInstance(token);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Cannot instantiate synthetic getter fixture", exception);
        }
    }

    private static Class<?> defineType() {
        byte[] bytes = generateClassBytes();
        try {
            return MethodHandles.lookup().defineClass(bytes);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot define synthetic getter fixture", exception);
        }
    }

    private static byte[] generateClassBytes() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        String internalName = GENERATED_CLASS_NAME.replace('.', '/');
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, internalName, null, "java/lang/Object", null);

        // 私有字段 token
        cw.visitField(Opcodes.ACC_PRIVATE, "token", "Ljava/lang/String;", null, null).visitEnd();

        // 构造器 (String token)
        MethodVisitor ctor = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/lang/String;)V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitVarInsn(Opcodes.ALOAD, 1);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, internalName, "token", "Ljava/lang/String;");
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        // public synthetic String getToken()
        MethodVisitor getter = cw.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, "getToken", "()Ljava/lang/String;", null, null);
        getter.visitCode();
        getter.visitVarInsn(Opcodes.ALOAD, 0);
        getter.visitFieldInsn(Opcodes.GETFIELD, internalName, "token", "Ljava/lang/String;");
        getter.visitInsn(Opcodes.ARETURN);
        getter.visitMaxs(0, 0);
        getter.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }
}
