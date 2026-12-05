package com.github.archtiger.bytebean.core.support.utils;

import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;

import java.lang.reflect.Method;

/**
 * 辅助类，用于 ASM 字节码生成时的一些辅助操作
 *
 * @author ZIJIDELU
 */
public class AsmUtil {

    /** 字段访问器索引异常消息前缀：两条实现路径（字节码生成 / VarHandle）共用，避免手写字符串漂移 */
    public static final String INVALID_FIELD_INDEX_PREFIX = "Invalid field index: ";

    /** 方法访问器索引异常消息前缀：两条实现路径（字节码生成 / MethodHandle）及聚合层共用 */
    public static final String INVALID_METHOD_INDEX_PREFIX = "Invalid method index: ";

    /** 构造器索引异常消息前缀：字节码生成器与聚合层 ConstructorAccessors 共用，避免误用字段前缀或手写字符串漂移 */
    public static final String INVALID_CONSTRUCTOR_INDEX_PREFIX = "Invalid constructor index: ";

    /** 字段不可写异常消息前缀：两条实现路径共用 */
    public static final String CANNOT_WRITE_FIELD_PREFIX = "Cannot write field at index: ";

    /**
     * 「参数数量不符」异常消息前缀：与 JDK {@code Constructor.newInstance} 的消息格式对齐，
     * 完整消息为 {@code WRONG_ARGUMENT_COUNT_PREFIX + 实际个数 + ARG_COUNT_EXPECTED_INFIX + 期望个数}。
     * <p>
     * 改动来源：构造器路径迁移到官方 ASM 管线后，{@code AsmUtil} 与 {@code AsmEmitter} 两处都要发出
     * 同一条消息，按全局设计规范 1.3「消息字面量集中定义在 AsmUtil，禁止手写字符串」抽出常量。
     */
    public static final String WRONG_ARGUMENT_COUNT_PREFIX = "wrong number of arguments: ";

    /** 「参数数量不符」异常消息的中段连接词，后接期望参数个数，见 {@link #WRONG_ARGUMENT_COUNT_PREFIX} */
    public static final String ARG_COUNT_EXPECTED_INFIX = " expected: ";

    /**
     * 私有构造函数，防止实例化。
     */
    private AsmUtil() {
    }


    /**
     * 自动拆箱或强制类型转换非primitive 类型
     *
     * @param mv   方法访问器
     * @param type 字段类型
     */
    public static void unboxOrCast(MethodVisitor mv, Class<?> type) {
        if (type.isPrimitive()) {
            unboxIfNeeded(mv, type);
        } else {
            mv.visitTypeInsn(Opcodes.CHECKCAST, Type.getInternalName(type));
        }
    }

    /**
     * 自动装箱 primitive 类型
     *
     * @param mv   方法访问器
     * @param type 字段类型
     */
    public static void boxIfNeeded(MethodVisitor mv, Class<?> type) {
        if (!type.isPrimitive()) {
            return;
        }
        if (type == int.class) {
            mv.visitMethodInsn(Opcodes.INVOKESTATIC,
                    "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false);
        } else if (type == long.class) {
            mv.visitMethodInsn(Opcodes.INVOKESTATIC,
                    "java/lang/Long", "valueOf", "(J)Ljava/lang/Long;", false);
        } else if (type == boolean.class) {
            mv.visitMethodInsn(Opcodes.INVOKESTATIC,
                    "java/lang/Boolean", "valueOf", "(Z)Ljava/lang/Boolean;", false);
        } else if (type == double.class) {
            mv.visitMethodInsn(Opcodes.INVOKESTATIC,
                    "java/lang/Double", "valueOf", "(D)Ljava/lang/Double;", false);
        } else if (type == float.class) {
            mv.visitMethodInsn(Opcodes.INVOKESTATIC,
                    "java/lang/Float", "valueOf", "(F)Ljava/lang/Float;", false);
        } else if (type == char.class) {
            mv.visitMethodInsn(Opcodes.INVOKESTATIC,
                    "java/lang/Character", "valueOf", "(C)Ljava/lang/Character;", false);
        } else if (type == byte.class) {
            mv.visitMethodInsn(Opcodes.INVOKESTATIC,
                    "java/lang/Byte", "valueOf", "(B)Ljava/lang/Byte;", false);
        } else if (type == short.class) {
            mv.visitMethodInsn(Opcodes.INVOKESTATIC,
                    "java/lang/Short", "valueOf", "(S)Ljava/lang/Short;", false);
        } else {
            throw new UnsupportedOperationException(type.toString());
        }
    }

    /**
     * 自动拆箱 primitive 类型
     *
     * @param mv   方法访问器
     * @param type 字段类型
     */
    public static void unboxIfNeeded(MethodVisitor mv, Class<?> type) {
        if (!type.isPrimitive()) {
            return;
        }
        if (type == int.class) {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Integer");
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer", "intValue", "()I", false);
        } else if (type == long.class) {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Long");
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Long", "longValue", "()J", false);
        } else if (type == boolean.class) {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Boolean");
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Boolean", "booleanValue", "()Z", false);
        } else if (type == double.class) {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Double");
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Double", "doubleValue", "()D", false);
        } else if (type == float.class) {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Float");
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Float", "floatValue", "()F", false);
        } else if (type == char.class) {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Character");
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Character", "charValue", "()C", false);
        } else if (type == byte.class) {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Byte");
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Byte", "byteValue", "()B", false);
        } else if (type == short.class) {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Short");
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Short", "shortValue", "()S", false);
        } else {
            throw new UnsupportedOperationException(type.toString());
        }
    }

    /**
     * 根据类型获取对应的加载指令
     * <p>
     * 适用于从局部变量加载基本类型或引用类型值的场景，支持 field、method、constructor、bean 等
     *
     * @param type 类型
     * @return 加载指令 opcode (ILOAD, LLOAD, FLOAD, DLOAD, ALOAD)
     */
    public static int getLoadOpcode(Class<?> type) {
        if (type == long.class) {
            return Opcodes.LLOAD;
        } else if (type == float.class) {
            return Opcodes.FLOAD;
        } else if (type == double.class) {
            return Opcodes.DLOAD;
        } else if (type.isPrimitive()) {
            // byte, short, int, char, boolean 都使用 ILOAD
            return Opcodes.ILOAD;
        } else {
            // 引用类型使用 ALOAD
            return Opcodes.ALOAD;
        }
    }

    /**
     * 根据类型获取对应的返回指令
     * <p>
     * 适用于方法返回基本类型或引用类型值的场景，支持 field、method、constructor、bean 等
     *
     * @param type 类型
     * @return 返回指令 opcode (IRETURN, LRETURN, FRETURN, DRETURN, RETURN, ARETURN)
     */
    public static int getReturnOpcode(Class<?> type) {
        if (type == void.class) {
            return Opcodes.RETURN;
        } else if (type == long.class) {
            return Opcodes.LRETURN;
        } else if (type == float.class) {
            return Opcodes.FRETURN;
        } else if (type == double.class) {
            return Opcodes.DRETURN;
        } else if (type.isPrimitive()) {
            // byte, short, int, char, boolean 都使用 IRETURN
            return Opcodes.IRETURN;
        } else {
            // 引用类型使用 ARETURN
            return Opcodes.ARETURN;
        }
    }

    /**
     * 生成抛出 IllegalArgumentException 的字节码
     * <p>
     * 生成的字节码等价于:
     * <pre>
     * throw new IllegalArgumentException("Invalid field index: " + index);
     * </pre>
     *
     * @param mv 方法访问器
     */
    public static void throwIAEForField(MethodVisitor mv) {
        throwIAE(mv, INVALID_FIELD_INDEX_PREFIX);
    }

    /**
     * 生成抛出 IllegalArgumentException 的字节码
     *
     * @param mv 方法访问器
     */
    public static void throwIAEForMethod(MethodVisitor mv) {
        throwIAE(mv, INVALID_METHOD_INDEX_PREFIX);
    }

    /**
     * 生成抛出 IllegalArgumentException 的字节码
     * <p>
     * 改为引用 {@link #INVALID_CONSTRUCTOR_INDEX_PREFIX} 常量（原为内联字面量），
     * 与聚合层非法索引消息共用同一前缀定义，避免两处字符串漂移。
     *
     * @param mv 方法访问器
     */
    public static void throwIAEForConstructor(MethodVisitor mv) {
        throwIAE(mv, INVALID_CONSTRUCTOR_INDEX_PREFIX);
    }

    /**
     * 生成「参数数量不符」的 IllegalArgumentException 字节码，消息格式与 JDK 反射一致：
     * {@code wrong number of arguments: <实际个数> expected: <期望个数>}。
     * <p>
     * 调用前由调用方在栈顶压入实际参数个数（int）；期望个数在生成期已知，作为常量拼入消息。
     * 用于构造器访问器 newInstance(int, Object...) 与 newInstance() 的参数数量校验，
     * 使参数不符时的异常类型与消息与 JDK Constructor.newInstance 对齐（用例文档附录 B）。
     *
     * @param mv       方法访问器
     * @param expected 构造器期望的参数个数（生成期常量）
     */
    public static void throwIAEForArgumentCount(MethodVisitor mv, int expected) {
        // 入口栈：[actual:int]，构建 StringBuilder("wrong number of arguments: " + actual + " expected: N")
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        mv.visitInsn(Opcodes.DUP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
        mv.visitLdcInsn(WRONG_ARGUMENT_COUNT_PREFIX);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        // 栈此时为 [actual, sb]，交换后 append(I) 接收 sb 与实际个数
        mv.visitInsn(Opcodes.SWAP);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(I)Ljava/lang/StringBuilder;", false);
        mv.visitLdcInsn(ARG_COUNT_EXPECTED_INFIX + expected);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString",
                "()Ljava/lang/String;", false);
        // 栈为 [message]，按 throwIAE 的同一模式构造并抛出 IllegalArgumentException
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalArgumentException");
        mv.visitInsn(Opcodes.DUP_X1);
        mv.visitInsn(Opcodes.SWAP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>",
                "(Ljava/lang/String;)V", false);
        mv.visitInsn(Opcodes.ATHROW);
    }

    /**
     * 按 owner 类型生成正确的调用指令。
     *
     * <p>类方法（含 private，生成类与声明类是 nestmate）使用 {@code INVOKEVIRTUAL}；
     * 接口方法使用 {@code INVOKEINTERFACE}。owner 统一取方法声明类，使基础 invoker 只依赖当前类。
     *
     * @param mv          方法访问器
     * @param method      被调用的反射方法
     * @param ownerClass  调用 owner，通常为 method.getDeclaringClass()
     */
    public static void visitMethodInvoke(MethodVisitor mv, Method method, Class<?> ownerClass) {
        boolean isInterface = ownerClass.isInterface();
        int opcode = isInterface ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL;
        mv.visitMethodInsn(opcode, Type.getInternalName(ownerClass), method.getName(),
                Type.getMethodDescriptor(method), isInterface);
    }

    /**
     * 生成抛出 IllegalArgumentException 的字节码
     * <p>
     * 生成的字节码等价于:
     * <pre>
     * throw new IllegalArgumentException(messagePrefix + index);
     * </pre>
     *
     * @param mv            方法访问器
     * @param messagePrefix 错误消息前缀
     */
    public static void throwIAE(MethodVisitor mv, String messagePrefix) {
        // ============================================================
        // 步骤1: 创建 StringBuilder 用于构建异常信息
        // ============================================================
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        mv.visitInsn(Opcodes.DUP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);

        // ============================================================
        // 步骤2: 追加错误消息前缀
        // ============================================================
        mv.visitLdcInsn(messagePrefix);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);

        // ============================================================
        // 步骤3: 追加索引值
        // ============================================================
        mv.visitVarInsn(Opcodes.ILOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(I)Ljava/lang/StringBuilder;", false);

        // ============================================================
        // 步骤4: 转换为 String
        // ============================================================
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString", "()Ljava/lang/String;", false);

        // ============================================================
        // 步骤5: 创建异常对象
        // ============================================================
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalArgumentException");
        mv.visitInsn(Opcodes.DUP_X1);
        mv.visitInsn(Opcodes.SWAP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>", "(Ljava/lang/String;)V", false);

        // ============================================================
        // 步骤6: 抛出异常
        // ============================================================
        mv.visitInsn(Opcodes.ATHROW);
    }

    /**
     * 返回字段类型在栈上占用的 slot 数量
     *
     * @param type 字段类型
     * @return 字段类型在栈上占用的 slot 数量
     */
    public static int slotSize(Class<?> type) {
        if (type == long.class || type == double.class) {
            return 2;
        }
        return 1;
    }
}
