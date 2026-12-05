package com.github.archtiger.bytebean.core.bytecode.field;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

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

        // instance 强转放在 switch 外部一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(castedInstanceSlot, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[fields.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = e.newLabel();

        e.tableSwitch(0, fields.size() - 1, defaultLabel, labels);

        for (int i = 0; i < fields.size(); i++) {
            FieldAccessMeta access = fields.get(i);
            Field f = access.field();
            e.mark(labels[i]);

            // 拒绝处理：类型不匹配或不可写字段
            if (f.getType() != primitiveType || !access.writable()) {
                e.gotoLabel(defaultLabel);
                continue;
            }

            e.load(castedInstanceSlot, targetClass);
            e.load(3, primitiveType);
            e.putField(targetClass, f.getName(), f.getType());
            e.returnValue(void.class);
        }

        // 索引越界 / 类型不匹配 / 写 final 兜底
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
