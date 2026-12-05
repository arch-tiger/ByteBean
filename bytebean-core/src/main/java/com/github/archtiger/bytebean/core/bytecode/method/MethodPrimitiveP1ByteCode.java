package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 单基本类型参数方法调用字节码实现，为 MethodInvoker 生成无装箱开销的单参数方法调用字节码。
 * <p>
 * 该类专门处理第一个参数为基本类型（如 int、long 等）的方法调用，直接接收基本类型值，
 * 避免了装箱拆箱的性能损耗。
 * <p>
 * 生成的字节码具有以下特点：
 * <ul>
 *   <li>在方法入口处一次性完成类型转换</li>
 *   <li>使用 tableswitch 实现 O(1) 索引到方法的映射</li>
 *   <li>直接使用基本类型参数</li>
 *   <li>对基本类型返回值执行自动装箱</li>
 *   <li>参数类型不匹配时跳转到 default 分支</li>
 *   <li>索引越界时抛出 IllegalArgumentException</li>
 * </ul>
 * <p>
 * 指令一律通过 {@link ByteCodeEmitter} 发出，本类不接触 ASM 类型（ASM 只存在于 {@code core.bytecode} 包内）。
 * <p>
 * <b>API对应：</b> {@code Object invoke<Primitive>1(int index, Object instance, <primitive> arg)}
 *
 * @author ZIJIDELU
 */
final class MethodPrimitiveP1ByteCode implements MethodBodyWriter {

    /**
     * 目标类，用于类型检查和字节码生成。
     */
    private final Class<?> targetClass;

    /**
     * 单参方法标识列表，按索引顺序排列（{@code MethodGroup.method1List()}）。
     */
    private final List<MethodIdentify> identifyMethodList;

    /**
     * 基本类型，只调用第一个参数为此类型的方法。
     */
    private final Class<?> primitiveType;

    /**
     * 构造函数。
     *
     * @param targetClass        目标类
     * @param identifyMethodList 单参方法标识列表
     * @param primitiveType      基本类型（如 int.class、long.class 等）
     */
    public MethodPrimitiveP1ByteCode(Class<?> targetClass, List<MethodIdentify> identifyMethodList, Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.identifyMethodList = identifyMethodList;
        this.primitiveType = primitiveType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // ============================================================
        // 方法签名: Object invoke<Primitive>1(int index, Object instance, <primitive> arg)
        // 局部变量表布局:
        //   slot 0: this
        //   slot 1: int index
        //   slot 2: Object instance
        //   slot 3: <primitive> arg（long / double 占 2 个 slot，其余占 1 个）
        //   slot 3 + valueSlotSize: TargetClass castedInstance（紧跟在参数之后）
        // ============================================================

        // ============================================================
        // 步骤1: 计算 slot 分配
        // ============================================================
        int valueSlotSize = ByteCodeEmitter.slotSize(primitiveType);
        int castedInstanceSlot = 3 + valueSlotSize;

        // ============================================================
        // 步骤2: 预加载并强转 instance
        // ============================================================
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(castedInstanceSlot, targetClass);

        // ============================================================
        // 步骤3: 加载索引并构建 tableswitch
        // ============================================================
        e.load(1, int.class);

        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = new ByteCodeLabel[identifyMethodList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        if (!identifyMethodList.isEmpty()) {
            e.tableSwitch(identifyMethodList.get(0).index(),
                    identifyMethodList.get(identifyMethodList.size() - 1).index(), defaultLabel, labels);
        } else {
            e.gotoLabel(defaultLabel);
        }

        // ============================================================
        // 步骤4: 生成 case 分支
        // ============================================================
        for (int i = 0; i < identifyMethodList.size(); i++) {
            Method method = identifyMethodList.get(i).access().method();
            e.mark(labels[i]);

            // 防御性检查：基本类型加载指令（如 ILOAD、LLOAD）如果类型不匹配，
            // 会导致 VerifyError 或更严重的 JVM 行为，必须在此拦截
            Class<?>[] paramTypes = method.getParameterTypes();
            if (paramTypes.length != 1 || paramTypes[0] != primitiveType) {
                e.gotoLabel(defaultLabel);
                continue;
            }

            // 加载强转后的 instance
            e.load(castedInstanceSlot, targetClass);

            // 加载基本类型参数（固定在 slot 3，按类型自动选择 ILOAD / LLOAD / FLOAD / DLOAD）
            e.load(3, primitiveType);

            // 调用目标方法：按声明类 owner 选择调用指令，接口用 INVOKEINTERFACE，
            // 类方法（含 private，生成类与声明类是 nestmate）用 INVOKEVIRTUAL
            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);

            // void 方法返回 null，其余按返回类型装箱后返回
            if (method.getReturnType() == void.class) {
                e.pushNull();
            } else {
                e.box(method.getReturnType());
            }
            e.returnValue(Object.class);
        }

        // ============================================================
        // 步骤5: 处理 default 分支（索引越界 / 参数类型不匹配）
        // ============================================================
        e.mark(defaultLabel);
        e.throwInvalidIndex(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);

        // 栈映射帧与 max 值由 ByteCodeSkeleton 的 ClassWriter（COMPUTE_FRAMES | COMPUTE_MAXS）统一计算
    }
}
