package com.github.archtiger.bytebean.core.bytecode.constructor;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 构造器访问实现类
 * <p>
 * 实现 {@link com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker#newInstance(int, Object...)} 方法
 * 使用 tableswitch 指令实现高效的构造器调用
 * 支持自动拆装箱功能
 * <p>
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不接触 ASM 类型（迁移到官方 ASM 管线时的改动点）。
 *
 * @author ZIJIDELU
 */
final class ConstructorByteCode implements MethodBodyWriter {

    /**
     * 目标类，用于分配对象与调用构造器。
     */
    private final Class<?> targetClass;

    /**
     * 构造器访问元数据列表，按索引顺序排列，用于生成 switch 分支。
     */
    private final List<ConstructorAccessMeta> constructors;

    /**
     * 创建构造器字节码实现
     *
     * @param targetClass  目标类
     * @param constructors 构造器访问元数据列表
     */
    public ConstructorByteCode(Class<?> targetClass, List<ConstructorAccessMeta> constructors) {
        this.targetClass = targetClass;
        this.constructors = constructors;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // ============================================================
        // 方法签名: Object newInstance(int index, Object... args)
        // 局部变量表布局:
        //   slot 0: this
        //   slot 1: int index
        //   slot 2: Object[] args
        // ============================================================

        // ============================================================
        // 步骤1: 加载索引参数，准备进行 switch 分支选择
        // ============================================================
        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[constructors.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        // ============================================================
        // 步骤2: 生成 tableswitch 指令
        // ============================================================
        e.tableSwitch(0, constructors.size() - 1, defaultLabel, labels);

        // ============================================================
        // 步骤3: 为每个构造器生成对应的 case 分支
        // ============================================================
        for (int i = 0; i < constructors.size(); i++) {
            Constructor<?> constructor = constructors.get(i).constructor();
            e.mark(labels[i]);

            // ========================================================
            // 步骤3.2: 在堆上分配新对象
            // ========================================================
            // NEW: 分配目标类实例；DUP: 复制引用，一份交给 <init> 消费，一份留作返回值
            e.newObject(targetClass);
            e.dup();

            Class<?>[] paramTypes = constructor.getParameterTypes();

            // ========================================================
            // 步骤3.1: 校验参数数量（对齐 JDK 原生反射的 IllegalArgumentException）。
            // 原实现不校验 args 长度：少传时 AALOAD 越界抛 ArrayIndexOutOfBoundsException，
            // 多传时静默忽略多余参数并实例化成功（违反参数数量不符必须拦截的契约）。
            // 这里只在数量不符时抛 IAE；数量一致时无额外分配，仅两条指令的比较开销。
            // 无参构造器跳过校验（EB-014 契约：无参构造器不读取 args，args 为 null 也应调用成功）。
            // ========================================================
            if (paramTypes.length > 0) {
                ByteCodeLabel argCountOk = e.newLabel();
                e.load(2, Object[].class);
                e.arrayLength();
                e.pushInt(paramTypes.length);
                e.ifIntEqual(argCountOk);
                // 不符：再把实际个数压回栈顶，交给消息拼装（栈上此时只剩 NEW/DUP 的两个引用）
                e.load(2, Object[].class);
                e.arrayLength();
                e.throwArgumentCountMismatch(paramTypes.length);
                e.mark(argCountOk);
            }

            for (int j = 0; j < paramTypes.length; j++) {
                // 加载 Object[] args
                e.load(2, Object[].class);
                // 加载数组索引 j（0..5 用 ICONST_n，其余 BIPUSH）
                e.pushInt(j);
                // AALOAD: 从数组中加载元素 args[j]
                e.arrayLoad(Object.class);
                // 自动拆箱或类型转换
                e.unboxOrCast(paramTypes[j]);
            }

            // ========================================================
            // 步骤3.4: INVOKESPECIAL 调用构造器 <init>
            // ========================================================
            e.invokeConstructor(targetClass, paramTypes);

            // ========================================================
            // 步骤3.5: ARETURN 返回新创建的实例
            // ========================================================
            e.returnValue(Object.class);
        }

        // ============================================================
        // 步骤4: 处理 default 分支（索引越界）
        // 消息前缀取 MessagePrefixes 常量，与聚合层 ConstructorAccessors 同源
        // ============================================================
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX);

        // 栈映射帧与 max 值由 ByteCodeSkeleton 的 ClassWriter（COMPUTE_FRAMES | COMPUTE_MAXS）统一计算
    }
}
