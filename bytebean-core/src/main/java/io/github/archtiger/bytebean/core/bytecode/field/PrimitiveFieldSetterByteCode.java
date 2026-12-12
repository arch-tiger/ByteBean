package io.github.archtiger.bytebean.core.bytecode.field;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Field;
import java.util.List;

/**
 * {@code FieldInvoker.setXxx(int, Object, <primitive>)} 的字节码实现。
 * <p>
 * 为指定基本类型字段生成无拆箱的写入字节码。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class PrimitiveFieldSetterByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 字段列表，按全局索引顺序排列 */
    private final List<FieldAccessMeta> fields;

    /** 目标基本类型，只匹配此类型的字段 */
    private final Class<?> primitiveType;

    public PrimitiveFieldSetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields, Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.fields = fields;
        this.primitiveType = primitiveType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 方法签名: void setXxx(int index, Object instance, <primitive> value)
        // 局部变量表: slot 0=this  slot 1=int index  slot 2=Object instance  slot 3=<primitive> value  slot 3+slotSize=Target castedInstance

        int castedInstanceSlot = 3 + ByteCodeEmitter.slotSize(primitiveType);

        // 目标类既没有该基本类型的字段、也没有不可写字段：任何索引都只能落到类型不符兜底，
        // 方法体只留抛异常；存在不可写字段时必须保留分派，以维持「不可写优先于类型不符」
        boolean anyNotWritable = fields.stream().anyMatch(access -> !access.writable());
        if (!anyNotWritable
                && fields.stream().noneMatch(access -> access.field().getType() == primitiveType)) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
            return;
        }

        // instance 强转放在 switch 外部一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(castedInstanceSlot, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel notWritableLabel = anyNotWritable ? e.newLabel() : null;
        ByteCodeLabel[] labels = new ByteCodeLabel[fields.size()];
        // 不可写与类型不符的索引表项直接指向对应兜底标签，不单独占 label 与 goto
        for (int i = 0; i < labels.length; i++) {
            FieldAccessMeta access = fields.get(i);
            if (!access.writable()) {
                labels[i] = notWritableLabel;
            } else if (access.field().getType() != primitiveType) {
                labels[i] = defaultLabel;
            } else {
                labels[i] = e.newLabel();
            }
        }

        e.tableSwitch(0, fields.size() - 1, defaultLabel, labels);

        for (int i = 0; i < fields.size(); i++) {
            FieldAccessMeta access = fields.get(i);
            Field f = access.field();

            // 不可写优先于类型不匹配；两者都已由表项直接指向兜底
            if (!access.writable() || f.getType() != primitiveType) {
                continue;
            }
            e.mark(labels[i]);

            e.load(castedInstanceSlot, targetClass);
            e.load(3, primitiveType);
            e.putField(targetClass, f.getName(), f.getType());
            e.returnValue(void.class);
        }

        // 索引越界 / 类型不匹配兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);

        // 仅在确实存在不可写字段时发出，无 final 字段的类不增加字节码体积
        if (anyNotWritable) {
            e.mark(notWritableLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.CANNOT_WRITE_FIELD_PREFIX);
        }
    }
}
