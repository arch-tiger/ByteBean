package io.github.archtiger.bytebean.core.bytecode.field;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Field;
import java.util.List;

/**
 * {@code FieldInvoker.getXxx(int, Object)} 的字节码实现。
 * <p>
 * 为指定基本类型字段生成无装箱的读取字节码。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class PrimitiveFieldGetterByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 字段列表，按全局索引顺序排列 */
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

        // 目标类没有该基本类型的字段：任何索引都只能落到类型不符兜底，
        // 方法体只留抛异常，省掉强转、tableswitch 与全部分支
        if (fields.stream().noneMatch(access -> access.field().getType() == primitiveType)) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
            return;
        }

        // instance 强转放在 switch 外部一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(3, targetClass);

        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[fields.size()];
        // 类型不符的索引表项直接指向兜底标签，不单独占 label 与 goto
        for (int i = 0; i < labels.length; i++) {
            labels[i] = fields.get(i).field().getType() == primitiveType ? e.newLabel() : defaultLabel;
        }

        e.tableSwitch(0, fields.size() - 1, defaultLabel, labels);

        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i).field();

            // 类型校验：只处理指定基本类型的字段，其余索引已由表项直接指向兜底
            if (f.getType() != primitiveType) {
                continue;
            }
            e.mark(labels[i]);

            e.load(3, targetClass);
            e.getField(targetClass, f.getName(), f.getType());
            e.returnValue(primitiveType);
        }

        // 索引越界 / 类型不匹配兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
    }
}
