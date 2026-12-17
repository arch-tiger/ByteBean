package io.github.archtiger.bytebean.core.internal.bytecode.field;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Field;
import java.util.List;

/**
 * {@code FieldInvoker.getXxx(int, Object)} 的字节码实现。
 * <p>
 * 为指定基本类型字段生成无装箱的读取字节码。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class PrimitiveFieldGetterByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 同一声明类的字段列表，按局部索引顺序排列：可写组在前、不可写组在后，组内按类型分段 */
    private final List<FieldAccessMeta> fields;

    /** 目标基本类型，只匹配此类型的字段 */
    private final Class<?> primitiveType;

    public PrimitiveFieldGetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields, Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.fields = fields;
        this.primitiveType = primitiveType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 方法签名: <primitive> getXxx(int index, Object instance)
        // 局部变量表: slot 0=this  slot 1=int index  slot 2=Object instance  slot 3=Target castedInstance

        // 依赖 resolveFields 的排序：同类型字段在可写区与不可写区各占一个连续段
        int writableLow = -1;
        int writableHigh = -1;
        int finalLow = -1;
        int finalHigh = -1;
        for (int i = 0; i < fields.size(); i++) {
            FieldAccessMeta access = fields.get(i);
            if (access.field().getType() != primitiveType) {
                continue;
            }
            if (access.writable()) {
                if (writableLow < 0) {
                    writableLow = i;
                }
                writableHigh = i;
            } else {
                if (finalLow < 0) {
                    finalLow = i;
                }
                finalHigh = i;
            }
        }

        // 目标类没有该基本类型的字段：任何索引都只能落到类型不符兜底，
        // 方法体只留抛异常，省掉强转、tableswitch 与全部分支
        if (writableLow < 0 && finalLow < 0) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
            return;
        }

        // instance 强转放在 switch 外部一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(3, targetClass);

        ByteCodeLabel defaultLabel = e.newLabel();
        // 可写段未命中时落到不可写段；没有不可写段时直接落到越界兜底
        ByteCodeLabel finalSegmentLabel = finalLow >= 0 ? e.newLabel() : defaultLabel;

        if (writableLow >= 0) {
            e.load(1, int.class);

            ByteCodeLabel[] labels = new ByteCodeLabel[writableHigh - writableLow + 1];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = e.newLabel();
            }

            e.tableSwitch(writableLow, writableHigh, finalSegmentLabel, labels);

            for (int i = writableLow; i <= writableHigh; i++) {
                Field f = fields.get(i).field();
                e.mark(labels[i - writableLow]);

                e.load(3, targetClass);
                e.getField(targetClass, f.getName(), f.getType());
                e.returnValue(primitiveType);
            }
        }

        if (finalLow >= 0) {
            e.mark(finalSegmentLabel);
            e.load(1, int.class);

            ByteCodeLabel[] labels = new ByteCodeLabel[finalHigh - finalLow + 1];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = e.newLabel();
            }

            e.tableSwitch(finalLow, finalHigh, defaultLabel, labels);

            for (int i = finalLow; i <= finalHigh; i++) {
                Field f = fields.get(i).field();
                e.mark(labels[i - finalLow]);

                e.load(3, targetClass);
                e.getField(targetClass, f.getName(), f.getType());
                e.returnValue(primitiveType);
            }
        }

        // 索引越界 / 类型不匹配兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
