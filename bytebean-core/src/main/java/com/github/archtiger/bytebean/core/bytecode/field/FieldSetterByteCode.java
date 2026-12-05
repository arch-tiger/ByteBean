package com.github.archtiger.bytebean.core.bytecode.field;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.util.List;

/**
 * 字段setter字节码实现，为FieldInvoker生成高性能字段写入字节码。
 * <p>
 * 该类通过tableswitch指令实现字段索引到字段写入的快速分发。
 * 生成的字节码具有以下特点：
 * <ul>
 *   <li>在方法入口处一次性完成类型转换，避免在switch分支内重复检查</li>
 *   <li>使用tableswitch实现O(1)索引到字段的映射</li>
 *   <li>对基本类型字段执行自动拆箱</li>
 *   <li>自动跳过final字段，拒绝修改</li>
 *   <li>索引越界或修改final字段时抛出IllegalArgumentException</li>
 * </ul>
 * <p>
 * <b>性能优化：</b>
 * 相比反射调用，此字节码实现可提供3-5倍的性能提升。
 *
 * @author ZIJIDELU
 */
final class FieldSetterByteCode implements MethodBodyWriter {

    /**
     * 目标类，用于类型检查和字节码生成。
     */
    private final Class<?> targetClass;

    /**
     * 字段访问元数据列表，按索引顺序排列，用于生成switch分支。
     */
    private final List<FieldAccessMeta> fields;

    /**
     * 构造函数。
     *
     * @param targetClass 目标类
     * @param fields      字段访问元数据列表
     */
    public FieldSetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields) {
        this.targetClass = targetClass;
        this.fields = fields;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // ============================================================
        // 步骤1: 将 instance 强制转换为目标类型
        // ============================================================
        // 方法签名: void set(int index, Object instance, Object value)
        // 局部变量表:
        //   slot 0: this
        //   slot 1: int index
        //   slot 2: Object instance
        //   slot 3: Object value
        //   slot 4: Target castedInstance
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(4, targetClass);

        // ============================================================
        // 步骤2: 加载索引参数并生成 tableswitch
        // ============================================================
        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[fields.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = e.newLabel();

        e.tableSwitch(0, fields.size() - 1, defaultLabel, labels);

        // ============================================================
        // 步骤3: 为每个字段生成对应的 case 分支
        // ============================================================
        for (int i = 0; i < fields.size(); i++) {
            FieldAccessMeta access = fields.get(i);
            e.mark(labels[i]);

            // 拒绝写入不可写字段（如 final）
            if (!access.writable()) {
                e.gotoLabel(defaultLabel);
                continue;
            }

            // 加载 slot 4 的 castedInstance 与 slot 3 的 value
            e.load(4, targetClass);
            e.load(3, Object.class);

            // 基本类型拆箱，引用类型强转到字段类型
            e.unboxOrCast(access.field().getType());

            // 写入字段值 (PUTFIELD)
            e.putField(targetClass, access.field().getName(), access.field().getType());

            // 返回
            e.returnValue(void.class);
        }

        // ============================================================
        // 步骤4: 处理 default 分支（索引越界 / 写不可写字段）
        // ============================================================
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);

        // 栈映射帧与 max 值由 ByteCodeSkeleton 的 ClassWriter（COMPUTE_FRAMES | COMPUTE_MAXS）统一计算
    }
}
