package io.github.archtiger.bytebean.core.bytecode.field;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.util.List;

/**
 * {@code FieldInvoker.set(int, Object, Object)} 的字节码实现。
 * <p>
 * 只按可写区 {@code [0, W)} 发一张连续跳转表；合法性由分派区间保证，
 * 区外索引落 default 抛 {@code Invalid field index}。
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class FieldSetterByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 同一声明类的字段列表，按局部索引顺序排列：可写组在前、不可写组在后，组内按类型分段 */
    private final List<FieldAccessMeta> fields;

    public FieldSetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields) {
        this.targetClass = targetClass;
        this.fields = fields;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 方法签名: void set(int index, Object instance, Object value)
        // 局部变量表: slot 0=this  slot 1=int index  slot 2=Object instance  slot 3=Object value  slot 4=Target castedInstance

        // 依赖 resolveFields 的排序：可写字段连续排在前面
        final int writableCount = (int) fields.stream().filter(FieldAccessMeta::writable).count();

        // 全部字段不可写：Java 层已拒绝所有索引，方法体只留兜底
        if (writableCount == 0) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
            return;
        }

        // instance 强转放在 switch 外部一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(4, targetClass);

        final ByteCodeLabel defaultLabel = e.newLabel();

        e.load(1, int.class);

        final ByteCodeLabel[] labels = new ByteCodeLabel[writableCount];
        for (int i = 0; i < writableCount; i++) {
            labels[i] = e.newLabel();
        }

        e.tableSwitch(0, writableCount - 1, defaultLabel, labels);

        for (int i = 0; i < writableCount; i++) {
            final FieldAccessMeta access = fields.get(i);
            e.mark(labels[i]);

            e.load(4, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(access.field().getType());
            e.putField(targetClass, access.field().getName(), access.field().getType());
            e.returnValue(void.class);
        }

        // 区间外索引落 default，统一抛 Invalid field index
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
