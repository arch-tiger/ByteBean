package io.github.archtiger.bytebean.core.internal.bytecode.field;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Field;
import java.util.List;

/**
 * {@code FieldInvoker.setXxx(int, Object, <primitive>)} 的字节码实现。
 * <p>
 * 只对该基本类型在可写区内的连续段发一张跳转表；合法性由分派区间保证，
 * 区外索引落 default 抛 {@code Invalid field index}。
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class PrimitiveFieldSetterByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 同一声明类的字段列表，按局部索引顺序排列：可写组在前、不可写组在后，组内按类型分段 */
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

        final int castedInstanceSlot = 3 + ByteCodeEmitter.slotSize(primitiveType);

        // 依赖 resolveFields 的排序：可写区 [0, W) 内该基本类型的字段构成一个连续段
        final int writableCount = (int) fields.stream().filter(FieldAccessMeta::writable).count();
        int low = -1;
        int high = -1;
        for (int i = 0; i < writableCount; i++) {
            if (fields.get(i).field().getType() == primitiveType) {
                if (low < 0) {
                    low = i;
                }
                high = i;
            }
        }

        // 可写区没有该类型字段：方法体只留兜底，由生成方法 default 抛 Invalid field index
        if (low < 0) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
            return;
        }

        // instance 强转放在 switch 外部一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(castedInstanceSlot, targetClass);

        final ByteCodeLabel defaultLabel = e.newLabel();

        e.load(1, int.class);

        final ByteCodeLabel[] labels = new ByteCodeLabel[high - low + 1];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        e.tableSwitch(low, high, defaultLabel, labels);

        for (int i = low; i <= high; i++) {
            final Field f = fields.get(i).field();
            e.mark(labels[i - low]);

            e.load(castedInstanceSlot, targetClass);
            e.load(3, primitiveType);
            e.putField(targetClass, f.getName(), f.getType());
            e.returnValue(void.class);
        }

        // 区间外索引落 default，统一抛 Invalid field index
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
