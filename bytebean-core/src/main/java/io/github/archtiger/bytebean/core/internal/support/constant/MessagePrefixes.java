package io.github.archtiger.bytebean.core.internal.support.constant;

/**
 * 两条实现路径共用的异常消息前缀常量容器。
 * <p>
 * field / method / constructor 三个组件各有两条实现路径：字节码生成管线（{@code core.internal.bytecode}）
 * 和 MethodHandle / VarHandle 路径。两条路径发出的异常消息字面量必须完全一致——
 * 本类集中存放所有消息前缀常量，禁止各路径手写字符串，避免消息漂移
 *
 * @author ZIJIDELU
 */
public class MessagePrefixes {

    /** 字段索引越界异常前缀 */
    public static final String INVALID_FIELD_INDEX_PREFIX = "Invalid field index: ";

    /** 方法索引越界异常前缀 */
    public static final String INVALID_METHOD_INDEX_PREFIX = "Invalid method index: ";

    /** 构造器索引越界异常前缀 */
    public static final String INVALID_CONSTRUCTOR_INDEX_PREFIX = "Invalid constructor index: ";

    /** 目标类不存在无参构造器异常前缀，后接目标类全限定名 */
    public static final String NO_NO_ARG_CONSTRUCTOR_PREFIX = "No no-arg constructor: ";

    /**
     * 参数数量不符异常前缀，与 JDK {@code Constructor.newInstance} 消息格式对齐。
     * <p>
     * 完整消息拼接：{@code WRONG_ARGUMENT_COUNT_PREFIX + 实际个数 + ARG_COUNT_EXPECTED_INFIX + 期望个数}。
     */
    public static final String WRONG_ARGUMENT_COUNT_PREFIX = "wrong number of arguments: ";

    /** 参数数量不符异常的中段连接词，后接期望参数个数 */
    public static final String ARG_COUNT_EXPECTED_INFIX = " expected: ";

    /** 解析规模超限异常前缀，后接目标类全限定名与超限项说明 */
    public static final String RESOLVER_LIMIT_PREFIX = "ByteBean resolver limit exceeded: ";

    /** 方法返回类型不符异常前缀，后接索引、声明返回类型与期望类型 */
    public static final String METHOD_RETURN_TYPE_PREFIX = "Method return type at index ";

    /** 方法实参类型不符异常前缀，后接索引（Handle 路径独有的包装消息） */
    public static final String METHOD_ARGUMENT_TYPES_PREFIX = "Method argument types do not match at index ";

    /** 方法特化返回入口结果类型不符异常前缀，后接索引与期望类型 */
    public static final String METHOD_RESULT_PREFIX = "Method result at index ";

    private MessagePrefixes() {
    }
}
