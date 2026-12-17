package io.github.archtiger.bytebean.core.internal.bytecode.field;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.util.List;

/**
 * {@code FieldInvoker.set(int, Object, Object)} 的字节码实现。
 * <p>
 * 只按可写区 {@code [0, W)} 发一张连续跳转表；合法性由分派区间保证，
 * 区外索引落 default 抛 {@code Invalid field index}。
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class FieldSetterByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 本分片首个声明类局部索引；未分片时为 0。 */
    private final int low;

    /** 同一声明类的字段列表（本分片切片，仅可写），按局部索引顺序排列 */
    private final List<FieldAccessMeta> fields;

    /** 叶子入口的 slot 2 已是目标类型；公开入口仍需从 Object 强转。 */
    private final boolean targetInstanceAtSlot2;

    public FieldSetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields) {
        this(targetClass, 0, fields, false);
    }

    /**
     * 分片叶子模式的构造器。
     *
     * @param targetClass             目标类
     * @param low                     本分片的首局部索引
     * @param fields                  本分片覆盖的可写字段列表
     * @param targetInstanceAtSlot2   true 表示 slot 2 已是目标类型（router 传入），跳过 checkcast
     */
    public FieldSetterByteCode(Class<?> targetClass, int low, List<FieldAccessMeta> fields,
                              boolean targetInstanceAtSlot2) {
        this.targetClass = targetClass;
        this.low = low;
        this.fields = fields;
        this.targetInstanceAtSlot2 = targetInstanceAtSlot2;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 公开入口 slot: 0=this  1=index  2=instance  3=value  4=castedInstance
        // 叶子入口 slot: 0=this  1=index  2=targetInstance  3=value （slot 2 已是目标类型）

        // 依赖 resolveFields 的排序：可写字段连续排在前
        int firstWritablePos = -1;
        int writableCount = 0;
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).writable()) {
                if (firstWritablePos == -1) firstWritablePos = i;
                writableCount++;
            }
        }

        // 本分片无可用写字段：方法体只留兜底
        if (writableCount == 0) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
            return;
        }

        // N=1 直接路径（切片内仅一个可写字段）：跳过 tableswitch，仅比较唯一合法索引
        if (writableCount == 1) {
            writeSingle(e, fields.get(firstWritablePos), low + firstWritablePos);
            return;
        }

        // instance 强转放在 switch 外部一次完成
        int instanceSlot;
        if (!targetInstanceAtSlot2) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);
            instanceSlot = 4;
        } else {
            instanceSlot = 2;
        }

        // tableswitch 下界 = low + 首可写字段在切片中的位置
        int switchLow = low + firstWritablePos;
        int switchHigh = switchLow + writableCount - 1;

        final ByteCodeLabel defaultLabel = e.newLabel();
        e.load(1, int.class);

        final ByteCodeLabel[] labels = new ByteCodeLabel[writableCount];
        for (int i = 0; i < writableCount; i++) {
            labels[i] = e.newLabel();
        }

        e.tableSwitch(switchLow, switchHigh, defaultLabel, labels);

        for (int i = 0; i < writableCount; i++) {
            final FieldAccessMeta access = fields.get(firstWritablePos + i);
            e.mark(labels[i]);

            e.load(instanceSlot, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(access.field().getType());
            e.putField(targetClass, access.field().getName(), access.field().getType());
            e.returnValue(void.class);
        }

        // 区间外索引落 default，统一抛 Invalid field index
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }

    private void writeSingle(ByteCodeEmitter e, FieldAccessMeta sole, int expectedIndex) {
        int instanceSlot;
        if (!targetInstanceAtSlot2) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);
            instanceSlot = 4;
        } else {
            instanceSlot = 2;
        }

        ByteCodeLabel invalidLabel = e.newLabel();
        e.load(1, int.class);
        e.pushInt(expectedIndex);
        e.ifIntNotEqual(invalidLabel);

        e.load(instanceSlot, targetClass);
        e.load(3, Object.class);
        e.unboxOrCast(sole.field().getType());
        e.putField(targetClass, sole.field().getName(), sole.field().getType());
        e.returnValue(void.class);

        e.mark(invalidLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
