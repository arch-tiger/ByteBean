package io.github.archtiger.bytebean.core.bytecode.field;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Field;
import java.util.List;

/**
 * {@code FieldInvoker.get(int, Object)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发全局索引到目标字段。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class FieldGetterByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 同一声明类的字段列表，按局部索引顺序排列：可写组在前、不可写组在后，组内按类型分段 */
    private final List<FieldAccessMeta> fields;

    public FieldGetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields) {
        this.targetClass = targetClass;
        this.fields = fields;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 方法签名: Object get(int index, Object instance)
        // 局部变量表: slot 0=this  slot 1=int index  slot 2=Object instance  slot 3=Target castedInstance

        // instance 强转放在 switch 外部一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(3, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[fields.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = e.newLabel();

        e.tableSwitch(0, fields.size() - 1, defaultLabel, labels);

        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i).field();
            e.mark(labels[i]);

            e.load(3, targetClass);
            e.getField(targetClass, f.getName(), f.getType());
            e.box(f.getType());
            e.returnValue(Object.class);
        }

        // 索引越界兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
