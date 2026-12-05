package com.github.archtiger.bytebean.core.support.utils;

/**
 * 字节码生成路径与 MethodHandle / VarHandle 路径共用的异常消息字面量常量。
 * <p>
 * field / method / constructor 三个组件的字节码管线均已迁移到 {@code core.bytecode} 包内的
 * {@code ByteCodeSkeleton} / {@code ByteCodeEmitter} / {@code AsmEmitter} 抽象，指令级的
 * ASM 操作（拆装箱、加载 / 返回指令选择、方法调用指令等）统一收在 {@code AsmEmitter} 中，
 * 不再经由本类转发。本类因此只保留「消息前缀」常量，供两条实现路径引用同一份字面量，
 * 避免手写字符串漂移（全局 {@code docs/设计规范.md} §1.3）。
 *
 * @author ZIJIDELU
 */
public class AsmUtil {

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
     * 改动来源：构造器路径迁移到官方 ASM 管线后，{@code AsmUtil} 与 {@code AsmEmitter} 两处都要发出
     * 同一条消息，按全局设计规范 1.3「消息字面量集中定义在 AsmUtil，禁止手写字符串」抽出常量。
     */
    public static final String WRONG_ARGUMENT_COUNT_PREFIX = "wrong number of arguments: ";

    /** 「参数数量不符」异常消息的中段连接词，后接期望参数个数，见 {@link #WRONG_ARGUMENT_COUNT_PREFIX} */
    public static final String ARG_COUNT_EXPECTED_INFIX = " expected: ";

    /**
     * 私有构造函数，防止实例化。
     */
    private AsmUtil() {
    }
}
