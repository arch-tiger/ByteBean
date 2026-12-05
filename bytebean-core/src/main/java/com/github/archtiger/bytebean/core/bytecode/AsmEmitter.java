package com.github.archtiger.bytebean.core.bytecode;

import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * {@link ByteCodeEmitter} 的 ASM 实现。
 * <p>
 * 全包内唯一持有 ASM 指令语义的类：把高层操作翻译成具体 opcode，并负责类型名 / 描述符换算。
 * 之所以设计为包私有，是为了让 ASM 类型只出现在这一层——各组件子包的方法体写入器
 * 只依赖 {@link ByteCodeEmitter}，因此 shaded（relocation 后）类型不会进入任何对外 API 签名。
 * <p>
 * 约束：本类只做「一条高层操作 → 若干条底层指令」的映射，不持有生成期元数据（字段列表等），
 * 那些信息由各组件子包的 {@link MethodBodyWriter} 实现自己管理。
 *
 * @author archtiger
 */
final class AsmEmitter implements ByteCodeEmitter {

    /**
     * 底层 ASM 方法访问器，由 {@link ByteCodeSkeleton} 在展开方法时创建并负责收尾。
     */
    private final MethodVisitor mv;

    /**
     * 由 {@link ByteCodeSkeleton} 为每个方法创建一个写入器实例。
     *
     * @param mv 目标方法的 ASM 访问器，非 null
     */
    AsmEmitter(MethodVisitor mv) {
        this.mv = mv;
    }

    @Override
    public ByteCodeLabel newLabel() {
        return new ByteCodeLabel(new Label());
    }

    @Override
    public void mark(ByteCodeLabel label) {
        mv.visitLabel(label.label);
    }

    @Override
    public void load(int slot, Class<?> type) {
        mv.visitVarInsn(loadOpcode(type), slot);
    }

    @Override
    public void store(int slot, Class<?> type) {
        mv.visitVarInsn(storeOpcode(type), slot);
    }

    @Override
    public void getField(Class<?> owner, String name, Class<?> type) {
        mv.visitFieldInsn(Opcodes.GETFIELD, Type.getInternalName(owner), name, Type.getDescriptor(type));
    }

    @Override
    public void putField(Class<?> owner, String name, Class<?> type) {
        mv.visitFieldInsn(Opcodes.PUTFIELD, Type.getInternalName(owner), name, Type.getDescriptor(type));
    }

    @Override
    public void checkCast(Class<?> type) {
        mv.visitTypeInsn(Opcodes.CHECKCAST, Type.getInternalName(type));
    }

    @Override
    public void box(Class<?> type) {
        if (!type.isPrimitive()) {
            return;
        }
        // 装箱即调用包装类的静态 valueOf：描述符为 (基本类型描述符)包装类描述符
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, wrapperName(type), "valueOf",
                "(" + Type.getDescriptor(type) + ")" + wrapperDesc(type), false);
    }

    @Override
    public void unbox(Class<?> type) {
        if (!type.isPrimitive()) {
            return;
        }
        // 拆箱先强转到包装类，再调用对应的 xxxValue()
        String wrapper = wrapperName(type);
        mv.visitTypeInsn(Opcodes.CHECKCAST, wrapper);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, wrapper, unboxMethod(type),
                "()" + Type.getDescriptor(type), false);
    }

    @Override
    public void unboxOrCast(Class<?> type) {
        if (type.isPrimitive()) {
            unbox(type);
        } else {
            checkCast(type);
        }
    }

    @Override
    public void tableSwitch(int low, int high, ByteCodeLabel dflt, ByteCodeLabel[] labels) {
        // ASM 要求按索引顺序给出标签数组，长度必须覆盖 [low, high]
        Label[] targets = new Label[labels.length];
        for (int i = 0; i < labels.length; i++) {
            targets[i] = labels[i].label;
        }
        mv.visitTableSwitchInsn(low, high, dflt.label, targets);
    }

    @Override
    public void gotoLabel(ByteCodeLabel label) {
        mv.visitJumpInsn(Opcodes.GOTO, label.label);
    }

    @Override
    public void returnValue(Class<?> type) {
        mv.visitInsn(returnOpcode(type));
    }

    @Override
    public void throwInvalidIndex(String messagePrefix) {
        // 等价于: throw new IllegalArgumentException(messagePrefix + index)，index 取自 slot 1
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        mv.visitInsn(Opcodes.DUP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
        mv.visitLdcInsn(messagePrefix);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        mv.visitVarInsn(Opcodes.ILOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(I)Ljava/lang/StringBuilder;", false);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString",
                "()Ljava/lang/String;", false);
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalArgumentException");
        mv.visitInsn(Opcodes.DUP_X1);
        mv.visitInsn(Opcodes.SWAP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>",
                "(Ljava/lang/String;)V", false);
        mv.visitInsn(Opcodes.ATHROW);
    }

    @Override
    public void newObject(Class<?> type) {
        mv.visitTypeInsn(Opcodes.NEW, Type.getInternalName(type));
    }

    @Override
    public void dup() {
        mv.visitInsn(Opcodes.DUP);
    }

    @Override
    public void pushInt(int value) {
        if (value >= 0 && value <= 5) {
            mv.visitInsn(Opcodes.ICONST_0 + value);
        } else if (value <= Byte.MAX_VALUE) {
            mv.visitIntInsn(Opcodes.BIPUSH, value);
        } else {
            mv.visitIntInsn(Opcodes.SIPUSH, value);
        }
    }

    @Override
    public void arrayLength() {
        mv.visitInsn(Opcodes.ARRAYLENGTH);
    }

    @Override
    public void arrayLoad(Class<?> elementType) {
        mv.visitInsn(arrayLoadOpcode(elementType));
    }

    @Override
    public void ifIntEqual(ByteCodeLabel target) {
        mv.visitJumpInsn(Opcodes.IF_ICMPEQ, target.label);
    }

    @Override
    public void invokeConstructor(Class<?> owner, Class<?>... parameterTypes) {
        StringBuilder desc = new StringBuilder("(");
        for (Class<?> parameterType : parameterTypes) {
            desc.append(Type.getDescriptor(parameterType));
        }
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, Type.getInternalName(owner), "<init>",
                desc.append(")V").toString(), false);
    }

    @Override
    public void throwArgumentCountMismatch(int expected) {
        // 入口栈：[actual:int]，构建 "wrong number of arguments: " + actual + " expected: N"；
        // 消息字面量取 MessagePrefixes 常量，与 MethodHandle 路径同源（全局设计规范 1.3）
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        mv.visitInsn(Opcodes.DUP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
        mv.visitLdcInsn(MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        // 栈此时为 [actual, sb]，交换后 append(I) 接收 sb 与实际个数
        mv.visitInsn(Opcodes.SWAP);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(I)Ljava/lang/StringBuilder;", false);
        mv.visitLdcInsn(MessagePrefixes.ARG_COUNT_EXPECTED_INFIX + expected);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString",
                "()Ljava/lang/String;", false);
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalArgumentException");
        mv.visitInsn(Opcodes.DUP_X1);
        mv.visitInsn(Opcodes.SWAP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>",
                "(Ljava/lang/String;)V", false);
        mv.visitInsn(Opcodes.ATHROW);
    }

    @Override
    public void pushNull() {
        mv.visitInsn(Opcodes.ACONST_NULL);
    }

    @Override
    public void invokeMethod(Class<?> owner, String name, Class<?> returnType, Class<?>... parameterTypes) {
        // 接口方法用 INVOKEINTERFACE，类方法（含 private，生成类与声明类是 nestmate）用 INVOKEVIRTUAL
        boolean isInterface = owner.isInterface();
        int opcode = isInterface ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL;
        Type[] asmParameterTypes = new Type[parameterTypes.length];
        for (int i = 0; i < parameterTypes.length; i++) {
            asmParameterTypes[i] = Type.getType(parameterTypes[i]);
        }
        String descriptor = Type.getMethodDescriptor(Type.getType(returnType), asmParameterTypes);
        mv.visitMethodInsn(opcode, Type.getInternalName(owner), name, descriptor, isInterface);
    }

    /**
     * 按类型返回加载 opcode：long→LLOAD，float→FLOAD，double→DLOAD，
     * 其余基本类型（byte/short/int/char/boolean）→ILOAD，引用类型→ALOAD。
     *
     * @param type 类型
     * @return 加载指令 opcode
     */
    private static int loadOpcode(Class<?> type) {
        if (type == long.class) {
            return Opcodes.LLOAD;
        } else if (type == float.class) {
            return Opcodes.FLOAD;
        } else if (type == double.class) {
            return Opcodes.DLOAD;
        } else if (type.isPrimitive()) {
            return Opcodes.ILOAD;
        } else {
            return Opcodes.ALOAD;
        }
    }

    /**
     * 按类型返回存储 opcode，规则与 {@link #loadOpcode(Class)} 对称。
     *
     * @param type 类型
     * @return 存储指令 opcode
     */
    private static int storeOpcode(Class<?> type) {
        if (type == long.class) {
            return Opcodes.LSTORE;
        } else if (type == float.class) {
            return Opcodes.FSTORE;
        } else if (type == double.class) {
            return Opcodes.DSTORE;
        } else if (type.isPrimitive()) {
            return Opcodes.ISTORE;
        } else {
            return Opcodes.ASTORE;
        }
    }

    /**
     * 按类型返回返回指令，{@code void} 为 RETURN，引用类型为 ARETURN。
     *
     * @param type 方法返回类型
     * @return 返回指令 opcode
     */
    private static int returnOpcode(Class<?> type) {
        if (type == void.class) {
            return Opcodes.RETURN;
        } else if (type == long.class) {
            return Opcodes.LRETURN;
        } else if (type == float.class) {
            return Opcodes.FRETURN;
        } else if (type == double.class) {
            return Opcodes.DRETURN;
        } else if (type.isPrimitive()) {
            return Opcodes.IRETURN;
        } else {
            return Opcodes.ARETURN;
        }
    }

    /**
     * 按数组元素类型返回加载 opcode，long/double 分别用 LALOAD/DALOAD，
     * 引用类型用 AALOAD，其余基本类型按 JVM 规范各自对应 BALOAD/CALOAD/SALOAD/IALOAD/FALOAD。
     *
     * @param elementType 数组元素类型
     * @return 数组加载指令 opcode
     */
    private static int arrayLoadOpcode(Class<?> elementType) {
        if (elementType == long.class) {
            return Opcodes.LALOAD;
        } else if (elementType == double.class) {
            return Opcodes.DALOAD;
        } else if (elementType == float.class) {
            return Opcodes.FALOAD;
        } else if (elementType == char.class) {
            return Opcodes.CALOAD;
        } else if (elementType == short.class) {
            return Opcodes.SALOAD;
        } else if (elementType == boolean.class || elementType == byte.class) {
            return Opcodes.BALOAD;
        } else if (elementType.isPrimitive()) {
            return Opcodes.IALOAD;
        } else {
            return Opcodes.AALOAD;
        }
    }

    /**
     * 基本类型对应的包装类内部名。
     *
     * @param type 基本类型
     * @return 包装类 ASM 内部名
     * @throws UnsupportedOperationException 传入的非八种基本类型
     */
    private static String wrapperName(Class<?> type) {
        if (type == int.class) {
            return "java/lang/Integer";
        } else if (type == long.class) {
            return "java/lang/Long";
        } else if (type == boolean.class) {
            return "java/lang/Boolean";
        } else if (type == double.class) {
            return "java/lang/Double";
        } else if (type == float.class) {
            return "java/lang/Float";
        } else if (type == char.class) {
            return "java/lang/Character";
        } else if (type == byte.class) {
            return "java/lang/Byte";
        } else if (type == short.class) {
            return "java/lang/Short";
        }
        throw new UnsupportedOperationException(type.toString());
    }

    /**
     * 包装类描述符（装箱后栈上的引用类型）。
     *
     * @param type 基本类型
     * @return 形如 {@code Ljava/lang/Integer;} 的描述符
     */
    private static String wrapperDesc(Class<?> type) {
        return "L" + wrapperName(type) + ";";
    }

    /**
     * 包装类上取值方法名（{@code xxxValue()}）。
     *
     * @param type 基本类型
     * @return 方法名
     */
    private static String unboxMethod(Class<?> type) {
        if (type == int.class) {
            return "intValue";
        } else if (type == long.class) {
            return "longValue";
        } else if (type == boolean.class) {
            return "booleanValue";
        } else if (type == double.class) {
            return "doubleValue";
        } else if (type == float.class) {
            return "floatValue";
        } else if (type == char.class) {
            return "charValue";
        } else if (type == byte.class) {
            return "byteValue";
        } else if (type == short.class) {
            return "shortValue";
        }
        throw new UnsupportedOperationException(type.toString());
    }
}
