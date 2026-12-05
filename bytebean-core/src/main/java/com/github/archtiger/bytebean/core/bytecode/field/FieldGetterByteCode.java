package com.github.archtiger.bytebean.core.bytecode.field;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Field;
import java.util.List;

/**
 * 字段getter字节码实现，为FieldInvoker生成高性能字段读取字节码。
 * <p>
 * 该类通过tableswitch指令实现字段索引到字段读取的快速分发。
 * 生成的字节码具有以下特点：
 * <ul>
 *   <li>在方法入口处一次性完成类型转换，避免在switch分支内重复检查</li>
 *   <li>使用tableswitch实现O(1)索引到字段的映射</li>
 *   <li>对基本类型字段执行自动装箱</li>
 *   <li>索引越界时抛出IllegalArgumentException</li>
 * </ul>
 * <p>
 * <b>性能优化：</b>
 * 相比反射调用，此字节码实现可提供3-5倍的性能提升。
 *
 * @author ZIJIDELU
 */
final class FieldGetterByteCode implements MethodBodyWriter {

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
    public FieldGetterByteCode(Class<?> targetClass, List<FieldAccessMeta> fields) {
        this.targetClass = targetClass;
        this.fields = fields;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // ============================================================
        // 步骤1: 将参数中的 instance 强制转换为目标类型
        // 放在 switch 外部，避免在 case 内部重复进行类型检查
        // ============================================================
        // 方法签名: Object get(int index, Object instance)
        // 局部变量表:
        //   slot 0: this
        //   slot 1: int index
        //   slot 2: Object instance
        //   slot 3: Target castedInstance
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(3, targetClass);

        // ============================================================
        // 步骤2: 加载索引参数并生成 tableswitch（O(1) 分发）
        // ============================================================
        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[fields.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = e.newLabel();

        e.tableSwitch(0, fields.size() - 1, defaultLabel, labels);

        // ============================================================
        // 步骤3: 生成各个 case 分支
        // ============================================================
        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i).field();
            e.mark(labels[i]);

            // 读取字段值 (直接使用 slot 3 中已转换好的对象)
            e.load(3, targetClass);
            e.getField(targetClass, f.getName(), f.getType());

            // 基本类型装箱
            e.box(f.getType());

            // 返回结果
            e.returnValue(Object.class);
        }

        // ============================================================
        // 步骤4: 处理 default 分支（索引越界）
        // 消息前缀复用 MessagePrefixes 常量，保证与 VarHandle 路径一致（INV-05）
        // ============================================================
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);

        // 栈映射帧与 max 值由 ByteCodeSkeleton 的 ClassWriter（COMPUTE_FRAMES | COMPUTE_MAXS）统一计算
    }
}
