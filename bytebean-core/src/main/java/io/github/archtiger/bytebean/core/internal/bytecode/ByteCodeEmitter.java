package io.github.archtiger.bytebean.core.internal.bytecode;

/**
 * 字节码指令写入器抽象，把 ASM 类型完全封在 core.internal.bytecode 包内。
 * 组件子包的方法体写入器只依赖本接口发出指令，不接触 ASM 类型。
 * 类型参数统一用 {@link Class} 表达，内部自行换算 ASM 内部名与描述符。
 * 指令按调用顺序原样发出，收尾由 {@link ByteCodeSkeleton} 统一处理。
 */
public interface ByteCodeEmitter {

    /**
     * 返回类型在局部变量表 / 操作数栈上占用的 slot 数量。
     * <p>
     * long 与 double 占 2 个 slot，其余（含引用类型）占 1 个。
     *
     * @param type 字段或参数类型，非 null
     * @return 占用的 slot 数量（1 或 2）
     */
    static int slotSize(Class<?> type) {
        return (type == long.class || type == double.class) ? 2 : 1;
    }

    /**
     * 创建一个未打点的分支标记。
     *
     * @return 新的标记句柄，供 {@link #mark(ByteCodeLabel)} 与跳转类方法使用
     */
    ByteCodeLabel newLabel();

    /**
     * 在当前指令位置打点。
     *
     * @param label 由本写入器创建的标记，重复打点会导致 ASM 校验失败
     */
    void mark(ByteCodeLabel label);

    /**
     * 从局部变量表加载值到栈顶，按类型自动选择 ILOAD / LLOAD / FLOAD / DLOAD / ALOAD。
     *
     * @param slot 局部变量槽位
     * @param type 变量类型，非 null
     */
    void load(int slot, Class<?> type);

    /**
     * 把栈顶值存入局部变量表，按类型自动选择 ISTORE / LSTORE / FSTORE / DSTORE / ASTORE。
     *
     * @param slot 局部变量槽位
     * @param type 变量类型，非 null
     */
    void store(int slot, Class<?> type);

    /**
     * 发出 {@code GETFIELD}：读取实例字段，值压入栈顶。
     *
     * @param owner 字段声明类（生成类需与其为 nestmate，否则私有字段无法访问）
     * @param name  字段名
     * @param type  字段类型，决定描述符
     */
    void getField(Class<?> owner, String name, Class<?> type);

    /**
     * 发出 {@code PUTFIELD}：把栈顶值写入实例字段（栈序需为 objectref, value）。
     *
     * @param owner 字段声明类
     * @param name  字段名
     * @param type  字段类型，决定描述符
     */
    void putField(Class<?> owner, String name, Class<?> type);

    /**
     * 发出 {@code GETSTATIC}：读取静态字段，值压入栈顶。
     *
     * @param owner 字段声明类
     * @param name  字段名
     * @param type  字段类型，决定描述符
     */
    void getStaticField(Class<?> owner, String name, Class<?> type);

    /**
     * 发出 {@code CHECKCAST}，把栈顶引用转换为目标类型。
     *
     * @param type 目标类型，非 null
     */
    void checkCast(Class<?> type);

    /**
     * 基本类型装箱：栈顶为基本类型值，压出对应包装类引用；引用类型不做任何事。
     *
     * @param type 栈顶值的类型
     */
    void box(Class<?> type);

    /**
     * 基本类型拆箱：栈顶为包装类引用，先 {@code CHECKCAST} 再调用 {@code xxxValue()}；引用类型不做任何事。
     *
     * @param type 目标基本类型
     */
    void unbox(Class<?> type);

    /**
     * 拆箱或强转：基本类型走 {@link #unbox(Class)}，引用类型走 {@link #checkCast(Class)}；
     * 目标类型恰为 {@link Object} 时跳过强转（{@code Object[]} 取出的元素静态类型已是 Object）。
     * <p>
     * 用于把 {@code Object} 参数适配到字段或方法参数类型。
     *
     * @param type 目标类型
     */
    void unboxOrCast(Class<?> type);

    /**
     * 发出 {@code tableswitch}：栈顶为 int 索引，按 [low, high] 连续区间分发。
     *
     * @param low    最小索引
     * @param high   最大索引
     * @param dflt   区间外的默认分支标记
     * @param labels 依次为 low..high 各索引的分支标记，长度必须等于 high - low + 1
     */
    void tableSwitch(int low, int high, ByteCodeLabel dflt, ByteCodeLabel[] labels);

    /**
     * 发出 {@code IUSHR}：弹出栈顶 int 与移位位数，压入无符号右移结果。
     */
    void unsignedShiftRight();

    /**
     * 以 {@code invokespecial} 调用当前生成类的私有方法。
     *
     * @param methodName     方法名
     * @param returnType     返回类型
     * @param parameterTypes 形参类型，按声明顺序
     */
    void invokeSelfPrivate(String methodName, Class<?> returnType, Class<?>... parameterTypes);

    /**
     * 以 {@code invokevirtual} 调用当前生成类的公开方法。
     *
     * @param methodName     方法名
     * @param returnType     返回类型
     * @param parameterTypes 形参类型，按声明顺序
     */
    void invokeSelfPublic(String methodName, Class<?> returnType, Class<?>... parameterTypes);

    /**
     * 发出与方法返回类型匹配的返回指令（RETURN / IRETURN / LRETURN / FRETURN / DRETURN / ARETURN）。
     *
     * @param type 方法返回类型，{@code void.class} 表示无返回值
     */
    void returnValue(Class<?> type);

    /**
     * 通过生成类自身的私有静态异常工厂构造并抛出 {@code IllegalArgumentException}，
     * 消息为 {@code messagePrefix + 索引}，索引从局部变量 slot 1 读取
     * （各访问器方法签名统一为 {@code xxx(int index, ...)}）。
     * <p>
     * 指令序列为 {@code LDC messagePrefix} + {@code ILOAD 1} + {@code INVOKESTATIC} + {@code ATHROW}：
     * 字符串拼接与异常构造全部下沉到工厂方法，调用点只留 7~8 字节（常量池下标超过 255 时 LDC 升为 LDC_W），
     * 避免每个兜底分支重复携带构造指令。
     * 调用前需保证栈为空；本方法以 {@code ATHROW} 结尾，不需要再发返回指令。
     * <p>
     * 前置条件：生成类必须已由 {@link ByteCodeSkeleton#defineInvalidIndexFactory()} 定义该工厂方法，
     * 否则运行期抛 {@code NoSuchMethodError}。
     *
     * @param messagePrefix 错误消息前缀，取自 {@code MessagePrefixes} 常量以保证各实现路径消息一致
     */
    void throwInvalidIndexViaFactory(String messagePrefix);

    /**
     * 构造并抛出消息为固定文本的 {@code IllegalArgumentException}。
     * <p>
     * 调用前需保证栈为空；本方法以 {@code ATHROW} 结尾。
     *
     * @param message 完整异常消息，由调用方在生成期拼接为字面量
     */
    void throwIllegalArgument(String message);

    /**
     * 发出 {@code NEW}：在堆上分配一个未初始化的 {@code type} 实例，引用压入栈顶。
     * <p>
     * 后续必须紧跟 {@link #dup()} 与 {@link #invokeConstructor(Class, Class[])}，
     * 否则 ASM 对未初始化对象的校验会失败。
     *
     * @param type 要实例化的类（生成类需与其为 nestmate，才能调用其 private 构造器）
     */
    void newObject(Class<?> type);

    /**
     * 发出 {@code DUP}：复制栈顶值，一份用于消费、一份留在栈上。
     */
    void dup();

    /**
     * 压入 int 常量，按值大小选最省字节的指令：-1..5 用 ICONST_n，
     * -128..127 用 BIPUSH，-32768..32767 用 SIPUSH，其余用 LDC。
     *
     * @param value 常量值
     */
    void pushInt(int value);

    /**
     * 发出数组元素加载指令，按元素类型选择：引用 → AALOAD，
     * boolean/byte → BALOAD，char → CALOAD，short → SALOAD，int → IALOAD，
     * long → LALOAD，float → FALOAD，double → DALOAD。
     * <p>
     * 调用前栈序需为 {@code [..., arrayref, index]}。
     *
     * @param elementType 数组元素类型
     */
    void arrayLoad(Class<?> elementType);

    /**
     * 发出 {@code IF_ICMPNE}：弹出栈顶两个 int，不相等时跳转到目标标记。
     *
     * @param target 跳转目标（须已在本方法内打点或稍后打点）
     */
    void ifIntNotEqual(ByteCodeLabel target);

    /**
     * 发出 {@code IF_ICMPLT}：弹出栈顶两个 int，前者小于后者时跳转到目标标记。
     *
     * @param target 跳转目标
     */
    void ifIntLessThan(ByteCodeLabel target);

    /**
     * 发出 {@code IF_ICMPGT}：弹出栈顶两个 int，前者大于后者时跳转到目标标记。
     *
     * @param target 跳转目标
     */
    void ifIntGreaterThan(ByteCodeLabel target);

    /**
     * 发出 {@code INVOKESPECIAL <init>}：按参数类型拼出构造器描述符并调用目标类构造器。
     * <p>
     * 调用前栈序需为 {@code [..., objectref, arg1, arg2...]}（长型参数占两格）。
     *
     * @param owner          构造器声明类
     * @param parameterTypes 构造器形参类型，按声明顺序
     */
    void invokeConstructor(Class<?> owner, Class<?>... parameterTypes);

    /**
     * 发出 {@code ACONST_NULL}：把 {@code null} 引用压入栈顶。
     * <p>
     * 用于 {@code void} 方法在 {@code Object} 返回值入口（如 {@code invoke}）中返回 {@code null}，
     * 与 JDK 反射 {@code Method.invoke} 对 {@code void} 方法的行为一致。
     */
    void pushNull();

    /**
     * 从 {@code fromSlot} 加载 Object 实例、强转为 {@code type} 并存入 {@code toSlot}。
     *
     * @param fromSlot 源局部变量槽位，存放 Object 实例
     * @param toSlot   目标局部变量槽位，存放强转后的实例
     * @param type     目标类型，非 null
     */
    default void castInstanceTo(int fromSlot, int toSlot, Class<?> type) {
        load(fromSlot, Object.class);
        checkCast(type);
        store(toSlot, type);
    }

    /**
     * 当实例尚未强转时完成强转，并返回实例所在的实际槽位。
     *
     * @param fromSlot    源局部变量槽位，存放目标类型或 Object 实例
     * @param toSlot      强转后存放目标类型实例的槽位
     * @param type        目标类型，非 null
     * @param alreadyCast true 表示入口已提供目标类型实例，无需强转
     * @return 实例所在的槽位
     */
    default int castInstanceIfNeeded(int fromSlot, int toSlot, Class<?> type, boolean alreadyCast) {
        if (alreadyCast) {
            return fromSlot;
        }
        castInstanceTo(fromSlot, toSlot, type);
        return toSlot;
    }

    /**
     * 以局部变量 slot 1 的 int 索引发出连续 tableswitch，并创建全部 case 标记。
     *
     * @param low  最小索引
     * @param size case 数量，对应区间 [low, low + size - 1]
     * @param dflt 区间外的默认分支标记
     * @return 依次为 low..low + size - 1 各索引的分支标记
     */
    default ByteCodeLabel[] switchOnIndex(int low, int size, ByteCodeLabel dflt) {
        load(1, int.class);
        ByteCodeLabel[] labels = new ByteCodeLabel[size];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = newLabel();
        }
        tableSwitch(low, low + size - 1, dflt, labels);
        return labels;
    }

    /**
     * 从 Object[] 参数数组按形参类型逐项取参并适配，压入调用栈。
     * 调用前需保证接收者已在栈底就位。
     *
     * @param arraySlot  Object[] 参数数组所在局部变量槽位
     * @param paramTypes 形参类型数组，按声明顺序
     */
    default void loadArguments(int arraySlot, Class<?>[] paramTypes) {
        for (int j = 0; j < paramTypes.length; j++) {
            load(arraySlot, Object[].class);
            pushInt(j);
            arrayLoad(Object.class);
            unboxOrCast(paramTypes[j]);
        }
    }

    /**
     * 将目标方法返回值适配为 Object 并返回：void 返回 null，其余装箱后返回。
     *
     * @param returnType 目标方法返回类型，{@code void.class} 表示无返回值
     */
    default void returnBoxed(Class<?> returnType) {
        if (returnType == void.class) {
            pushNull();
        } else {
            box(returnType);
        }
        returnValue(Object.class);
    }

    /**
     * 发出方法调用指令：按 {@code owner} 是否为接口自动选择 {@code INVOKEINTERFACE} 或 {@code INVOKEVIRTUAL}，
     * 描述符由返回类型与参数类型拼出，调用方不需要手写描述符字符串。
     * <p>
     * 调用前栈序需为 {@code [..., objectref, arg1, arg2...]}（长型参数占两格），
     * {@code objectref} 必须是 {@code owner} 或其子类型的实例。生成类需与 {@code owner} 为 nestmate，
     * 才能调用其 private 方法（见各组件生成器的 nestmate 隐藏类定义）。
     *
     * @param owner          方法声明类，决定调用指令与 owner 内部名
     * @param name           方法名
     * @param returnType     方法返回类型，{@code void.class} 表示无返回值
     * @param parameterTypes 方法形参类型，按声明顺序
     */
    void invokeMethod(Class<?> owner, String name, Class<?> returnType, Class<?>... parameterTypes);
}
