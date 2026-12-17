package io.github.archtiger.bytebean.core.internal.bytecode.field;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Field;
import java.util.List;

/**
 * {@code FieldInvoker.get(int, Object)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发声明类局部索引到目标字段。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class FieldGetterByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 本分片首个声明类局部索引；未分片时为 0。 */
    private final int low;

    /** 同一声明类的字段列表（本分片切片），按局部索引顺序排列 */
    private final List<FieldAccessMeta> fields;

    /** 叶子入口的 slot 2 已是目标类型；公开入口仍需从 Object 强转。 */
    private final boolean targetInstanceAtSlot2;

    public FieldGetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields) {
        this(targetClass, 0, fields, false);
    }

    /**
     * 分片叶子模式的构造器。
     *
     * @param targetClass             目标类
     * @param low                     本分片的首局部索引
     * @param fields                  本分片覆盖的字段列表
     * @param targetInstanceAtSlot2   true 表示 slot 2 已是目标类型（router 传入），跳过 checkcast
     */
    public FieldGetterByteCode(Class<?> targetClass, int low, List<FieldAccessMeta> fields,
                              boolean targetInstanceAtSlot2) {
        this.targetClass = targetClass;
        this.low = low;
        this.fields = fields;
        this.targetInstanceAtSlot2 = targetInstanceAtSlot2;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // N=1 直接路径：跳过 tableswitch，仅比较唯一合法索引
        if (fields.size() == 1) {
            writeSingle(e, fields.get(0), low);
            return;
        }

        // 公开入口 slot 2 是 Object instance，需 checkcast → slot 3
        // 叶子入口 slot 2 已经是 TargetClass 实例，直接用
        int instanceSlot = 2;
        if (!targetInstanceAtSlot2) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(3, targetClass);
            instanceSlot = 3;
        }

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[fields.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = e.newLabel();

        e.tableSwitch(low, low + fields.size() - 1, defaultLabel, labels);

        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i).field();
            e.mark(labels[i]);

            e.load(instanceSlot, targetClass);
            e.getField(targetClass, f.getName(), f.getType());
            e.box(f.getType());
            e.returnValue(Object.class);
        }

        // 索引越界兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }

    private void writeSingle(ByteCodeEmitter e, FieldAccessMeta sole, int expectedIndex) {
        int instanceSlot = 2;
        if (!targetInstanceAtSlot2) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(3, targetClass);
            instanceSlot = 3;
        }

        ByteCodeLabel invalidLabel = e.newLabel();
        e.load(1, int.class);
        e.pushInt(expectedIndex);
        e.ifIntNotEqual(invalidLabel);

        e.load(instanceSlot, targetClass);
        e.getField(targetClass, sole.field().getName(), sole.field().getType());
        e.box(sole.field().getType());
        e.returnValue(Object.class);

        e.mark(invalidLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
