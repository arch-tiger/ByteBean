package com.github.archtiger.bytebean.core.support.utils;

/**
 * 两条实现路径共用的异常消息前缀常量容器。
 * <p>
 * field / method / constructor 三个组件各有两条实现路径：字节码生成管线（{@code core.bytecode}）
 * 和 MethodHandle / VarHandle 路径。两条路径发出的异常消息字面量必须完全一致——
 * 本类集中存放所有消息前缀常量，禁止各路径手写字符串，避免消息漂移（全局 {@code docs/设计规范.md} §1.3）。
 * <p>
 * 命名说明：原名 {@code AsmUtil}，当初同时承担 ASM 辅助工具与消息常量两项职责；
 * ASM 操作已整体迁移到 {@link AsmEmitter} 后，本类仅剩消息字面量功能，因此更名为 {@code MessagePrefixes}，
 * 消除与 ASM 的误导性关联。
 *
 * @author ZIJIDELU
 */
public class MessagePrefixes {

    /** 字段访问器索引异常消息前缀：两条实现路径（字节码生成 / VarHandle）共用，避免手写字符串漂移 */
    public static final String INVALID_FIELD_INDEX_PREFIX = "Invalid field index: ";

    /** 方法访问器索引异常消息前缀：两条实现路径（字节码生成 / MethodHandle）及聚合层共用 */
    public static final String INVALID_METHOD_INDEX_PREFIX = "Invalid method index: ";

    /** 构造器索引异常消息前缀：字节码生成器与聚合层 ConstructorAccessors 共用，避免误用字段前缀或手写字符串漂移 */
    public static final String INVALID_CONSTRUCTOR_INDEX_PREFIX = "Invalid constructor index: ";

    /** 字段不可写异常消息前缀：两条实现路径共用 */
    public static final String CANNOT_WRITE_FIELD_PREFIX = "Cannot write field at index: ";

    /**
     * 「参数数量不符」异常消息前缀：与 JDK {@code Constructor.newInstance} 的消息格式对齐，
     * 完整消息为 {@code WRONG_ARGUMENT_COUNT_PREFIX + 实际个数 + ARG_COUNT_EXPECTED_INFIX + 期望个数}。
     * <p>
     * 改动来源：构造器路径迁移到官方 ASM 管线后，本类与 {@link AsmEmitter} 两处都要发出
     * 同一条消息，按全局设计规范 1.3「消息字面量集中定义在 MessagePrefixes，禁止手写字符串」抽出常量。
     */
    public static final String WRONG_ARGUMENT_COUNT_PREFIX = "wrong number of arguments: ";

    /** 「参数数量不符」异常消息的中段连接词，后接期望参数个数，见 {@link #WRONG_ARGUMENT_COUNT_PREFIX} */
    public static final String ARG_COUNT_EXPECTED_INFIX = " expected: ";

    /**
     * 私有构造函数，防止实例化。
     */
    private MessagePrefixes() {
    }
}
