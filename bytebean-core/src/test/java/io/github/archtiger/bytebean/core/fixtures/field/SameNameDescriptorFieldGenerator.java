package io.github.archtiger.bytebean.core.fixtures.field;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 生成 Java 源码无法表达的字段结构：同一声明类含同名、不同类型描述符的两个字段。
 */
public final class SameNameDescriptorFieldGenerator implements Opcodes {

    private static final String BASE_NAME = "io/github/archtiger/bytebean/core/SameNameDescriptorBaseEntity";
    private static final String CHILD_NAME = "io/github/archtiger/bytebean/core/SameNameDescriptorChildEntity";

    private SameNameDescriptorFieldGenerator() {
    }

    /**
     * 在独立类加载器中生成基类及其子类。
     *
     * @return 生成的基类与子类
     */
    public static GeneratedClasses generate() {
        final GeneratedClassLoader loader = new GeneratedClassLoader(
                SameNameDescriptorFieldGenerator.class.getClassLoader());
        final Class<?> baseClass = loader.define(BASE_NAME, baseBytecode());
        final Class<?> childClass = loader.define(CHILD_NAME, childBytecode());
        return new GeneratedClasses(baseClass, childClass);
    }

    private static byte[] baseBytecode() {
        final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(V17, ACC_PUBLIC | ACC_SUPER, BASE_NAME, null, "java/lang/Object", null);
        writer.visitField(ACC_PUBLIC, "dup", "I", null, null).visitEnd();
        writer.visitField(ACC_PUBLIC, "dup", "J", null, null).visitEnd();
        writePublicNoArgConstructor(writer, "java/lang/Object");
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] childBytecode() {
        final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(V17, ACC_PUBLIC | ACC_SUPER, CHILD_NAME, null, BASE_NAME, null);
        writePublicNoArgConstructor(writer, BASE_NAME);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void writePublicNoArgConstructor(ClassWriter writer, String superInternalName) {
        final MethodVisitor constructor = writer.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(ALOAD, 0);
        constructor.visitMethodInsn(INVOKESPECIAL, superInternalName, "<init>", "()V", false);
        constructor.visitInsn(RETURN);
        constructor.visitMaxs(1, 1);
        constructor.visitEnd();
    }

    /**
     * 生成结果。
     *
     * @param baseClass 声明两个同名字段的基类
     * @param childClass 继承基类的子类
     */
    public record GeneratedClasses(Class<?> baseClass, Class<?> childClass) {
    }

    private static final class GeneratedClassLoader extends ClassLoader {
        private GeneratedClassLoader(ClassLoader parent) {
            super(parent);
        }

        private Class<?> define(String name, byte[] bytecode) {
            return defineClass(name.replace('/', '.'), bytecode, 0, bytecode.length);
        }
    }
}
