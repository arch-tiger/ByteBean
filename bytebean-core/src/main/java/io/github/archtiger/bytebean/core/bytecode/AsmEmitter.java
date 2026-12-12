package io.github.archtiger.bytebean.core.bytecode;

import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * {@link ByteCodeEmitter} 的 ASM 实现，唯一持有 ASM 指令语义的类。
 * 设计为包私有，确保 ASM 类型（relocation 后）不会进入对外 API 签名。
 * 只做高层操作到 opcode 的映射，不持有生成期元数据。
 */
final class AsmEmitter implements ByteCodeEmitter {

    private final MethodVisitor mv;

    /** 生成类自身的内部名，供 INVOKESTATIC 调用自身私有静态方法 */
    private final String selfInternalName;

    AsmEmitter(MethodVisitor mv, String selfInternalName) {
        this.mv = mv;
        this.selfInternalName = selfInternalName;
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
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, wrapperName(type), "valueOf",
                "(" + Type.getDescriptor(type) + ")" + wrapperDesc(type), false);
    }

    @Override
    public void unbox(Class<?> type) {
        if (!type.isPrimitive()) {
            return;
        }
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
        pushStringBuilder();
        mv.visitLdcInsn(messagePrefix);
        appendIndexToPrefix();
        pushIllegalArgumentException();
        mv.visitInsn(Opcodes.ATHROW);
    }

    @Override
    public void throwInvalidIndexViaFactory(String messagePrefix) {
        mv.visitLdcInsn(messagePrefix);
        mv.visitVarInsn(Opcodes.ILOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, selfInternalName,
                ByteCodeSkeleton.INVALID_INDEX_FACTORY_NAME,
                ByteCodeSkeleton.INVALID_INDEX_FACTORY_DESCRIPTOR, false);
        mv.visitInsn(Opcodes.ATHROW);
    }

    /**
     * 写出生成类私有静态异常工厂的方法体：{@code (String prefix, int index) -> IllegalArgumentException}。
     * <p>
     * 前缀取 slot 0、索引取 slot 1，消息拼接指令与 {@link #throwInvalidIndex(String)} 共用，
     * 保证两种抛出方式的异常类型与消息完全一致。
     */
    void writeInvalidIndexFactoryBody() {
        pushStringBuilder();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        appendIndexToPrefix();
        pushIllegalArgumentException();
        mv.visitInsn(Opcodes.ARETURN);
    }

    /** 栈：[] → [StringBuilder]，已调用其无参构造器 */
    private void pushStringBuilder() {
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        mv.visitInsn(Opcodes.DUP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
    }

    /** 栈：[StringBuilder, prefix] → [message]，索引固定取局部变量 slot 1 */
    private void appendIndexToPrefix() {
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        mv.visitVarInsn(Opcodes.ILOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(I)Ljava/lang/StringBuilder;", false);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString",
                "()Ljava/lang/String;", false);
    }

    /** 栈：[message] → [IllegalArgumentException]，已调用其 String 构造器 */
    private void pushIllegalArgumentException() {
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalArgumentException");
        mv.visitInsn(Opcodes.DUP_X1);
        mv.visitInsn(Opcodes.SWAP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>",
                "(Ljava/lang/String;)V", false);
    }

    @Override
    public void throwIllegalArgument(String message) {
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalArgumentException");
        mv.visitInsn(Opcodes.DUP);
        mv.visitLdcInsn(message);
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
    public void ifIntGreaterOrEqual(ByteCodeLabel target) {
        mv.visitJumpInsn(Opcodes.IF_ICMPGE, target.label);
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
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        mv.visitInsn(Opcodes.DUP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
        mv.visitLdcInsn(MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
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
        boolean isInterface = owner.isInterface();
        int opcode = isInterface ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL;
        Type[] asmParameterTypes = new Type[parameterTypes.length];
        for (int i = 0; i < parameterTypes.length; i++) {
            asmParameterTypes[i] = Type.getType(parameterTypes[i]);
        }
        String descriptor = Type.getMethodDescriptor(Type.getType(returnType), asmParameterTypes);
        mv.visitMethodInsn(opcode, Type.getInternalName(owner), name, descriptor, isInterface);
    }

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

    private static String wrapperDesc(Class<?> type) {
        return "L" + wrapperName(type) + ";";
    }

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
