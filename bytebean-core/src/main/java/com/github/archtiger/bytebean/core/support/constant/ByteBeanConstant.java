package com.github.archtiger.bytebean.core.support.constant;

/**
 * ByteBean 核心常量定义。
 *
 * @author ZIJIDELU
 */
public interface ByteBeanConstant {
    /** 调用器类名前缀。 */
    String INVOKER_NAME_PREFIX = "ByteBean";

    /** 方法分片阈值，方法数超过此值时使用 MethodHandle 而非字节码。 */
    int METHOD_SHARDING_THRESHOLD_VALUE = 400;

    /** 字段分片阈值，字段数超过此值时使用 VarHandle 而非字节码。 */
    int FIELD_SHARDING_THRESHOLD_VALUE = 500;

    /** 构造器分片阈值，构造器数超过此值时使用 MethodHandle 而非字节码。 */
    int CONSTRUCTOR_SHARDING_THRESHOLD_VALUE = 20;
}
