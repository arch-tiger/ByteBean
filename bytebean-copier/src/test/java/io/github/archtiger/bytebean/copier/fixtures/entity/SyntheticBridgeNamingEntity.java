package io.github.archtiger.bytebean.copier.fixtures.entity;

import java.lang.invoke.MethodHandles;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * synthetic / 桥接命名入口夹具工厂：加载仅含 public synthetic getter 与 public 桥接 getter 的类。
 * <p>
 * 两个入口在源码中均无真实声明，用于验证视图不因产生方式过滤。
 */
public final class SyntheticBridgeNamingEntity {

    private static final String GENERATED_CLASS_NAME =
            "io.github.archtiger.bytebean.copier.fixtures.entity.SyntheticBridgeNamingGeneratedEntity";

    private static final Class<?> GENERATED_TYPE = defineType();

    private SyntheticBridgeNamingEntity() {
    }

    /**
     * 取得生成的命名视图类型。
     *
     * @return 含 synthetic 与桥接入口的类对象
     */
    public static Class<?> entityType() {
        return GENERATED_TYPE;
    }

    private static Class<?> defineType() {
        byte[] bytes = generateClassBytes();
        try {
            return MethodHandles.lookup().defineClass(bytes);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot define synthetic/bridge fixture", exception);
        }
    }

    private static byte[] generateClassBytes() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        String internalName = GENERATED_CLASS_NAME.replace('.', '/');
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, internalName, null, "java/lang/Object", null);

        // 字段 syn
        cw.visitField(Opcodes.ACC_PRIVATE, "syn", "Ljava/lang/String;", null, null).visitEnd();
        // 字段 bridge
        cw.visitField(Opcodes.ACC_PRIVATE, "bridge", "Ljava/lang/String;", null, null).visitEnd();

        // 构造器 ()
        MethodVisitor ctor = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        // public synthetic String getSynthetic()
        MethodVisitor synGetter = cw.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, "getSynthetic", "()Ljava/lang/String;", null, null);
        synGetter.visitCode();
        synGetter.visitVarInsn(Opcodes.ALOAD, 0);
        synGetter.visitFieldInsn(Opcodes.GETFIELD, internalName, "syn", "Ljava/lang/String;");
        synGetter.visitInsn(Opcodes.ARETURN);
        synGetter.visitMaxs(0, 0);
        synGetter.visitEnd();

        // public bridge String getBridge()
        MethodVisitor bridgeGetter = cw.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_BRIDGE, "getBridge", "()Ljava/lang/String;", null, null);
        bridgeGetter.visitCode();
        bridgeGetter.visitVarInsn(Opcodes.ALOAD, 0);
        bridgeGetter.visitFieldInsn(Opcodes.GETFIELD, internalName, "bridge", "Ljava/lang/String;");
        bridgeGetter.visitInsn(Opcodes.ARETURN);
        bridgeGetter.visitMaxs(0, 0);
        bridgeGetter.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }
}
