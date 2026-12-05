package com.github.archtiger.bytebean.core.bytecode.field;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.util.List;

/**
 * {@code FieldInvoker.set(int, Object, Object)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发全局索引到目标字段。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class FieldSetterByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 字段列表，按全局索引顺序排列 */
    private final List<FieldAccessMeta> fields;

    public FieldSetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields) {
        this.targetClass = targetClass;
        this.fields = fields;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 方法签名: void set(int index, Object instance, Object value)
        // 局部变量表: slot 0=this  slot 1=int index  slot 2=Object instance  slot 3=Object value  slot 4=Target castedInstance

        // instance 强转放在 switch 外部一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(4, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[fields.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = e.newLabel();

        e.tableSwitch(0, fields.size() - 1, defaultLabel, labels);

        for (int i = 0; i < fields.size(); i++) {
            FieldAccessMeta access = fields.get(i);
            e.mark(labels[i]);

            // 拒绝写入不可写字段（如 final）
            if (!access.writable()) {
                e.gotoLabel(defaultLabel);
                continue;
            }

            e.load(4, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(access.field().getType());
            e.putField(targetClass, access.field().getName(), access.field().getType());
            e.returnValue(void.class);
        }

        // 索引越界 / 写不可写字段兜底
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
