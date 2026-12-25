package io.github.archtiger.bytebean.core.internal.bytecode.field;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.bytecode.ShardingSupport;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;

import java.lang.reflect.Field;
import java.util.List;

/**
 * {@code FieldInvoker.get(int, Object)} 的字节码实现。
 * <p>
 * 通过 tableswitch 分发声明类局部索引到目标字段。
 *
 * @author ZIJIDELU
 */
final class FieldGetterByteCode implements MethodBodyWriter {

    private final Class<?> targetClass;

    /**
     * 本分片首个声明类局部索引；未分片时为 0。
     */
    private final int low;

    /**
     * 同一声明类的字段列表（本分片切片），按局部索引顺序排列
     */
    private final List<FieldAccessMeta> fields;

    /**
     * 叶子入口的 slot 2 已是目标类型；公开入口仍需从 Object 强转。
     */
    private final boolean targetInstanceAtSlot2;

    public FieldGetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields) {
        this(targetClass, 0, fields, false);
    }

    /**
     * 分片叶子模式的构造器。
     *
     * @param targetClass           目标类
     * @param low                   本分片的首局部索引
     * @param fields                本分片覆盖的字段列表
     * @param targetInstanceAtSlot2 true 表示 slot 2 已是目标类型（router 传入），跳过 checkcast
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

        int instanceSlot = ShardingSupport.instanceSlotOf(e, targetClass, targetInstanceAtSlot2);
        ShardingSupport.SwitchLabels sw = ShardingSupport.emitIndexSwitch(e, low, fields.size());

        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i).field();
            e.mark(sw.labels()[i]);

            e.load(instanceSlot, targetClass);
            e.getField(targetClass, f.getName(), f.getType());
            e.box(f.getType());
            e.returnValue(Object.class);
        }

        e.mark(sw.defaultLabel());
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }

    private void writeSingle(ByteCodeEmitter e, FieldAccessMeta sole, int expectedIndex) {
        int instanceSlot = ShardingSupport.instanceSlotOf(e, targetClass, targetInstanceAtSlot2);
        ByteCodeLabel invalidLabel = ShardingSupport.emitSingleIndexCheck(e, expectedIndex);

        e.load(instanceSlot, targetClass);
        e.getField(targetClass, sole.field().getName(), sole.field().getType());
        e.box(sole.field().getType());
        e.returnValue(Object.class);

        e.mark(invalidLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
