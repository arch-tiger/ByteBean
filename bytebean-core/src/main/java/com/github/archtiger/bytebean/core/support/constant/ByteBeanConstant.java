package com.github.archtiger.bytebean.core.support.constant;

/**
 * ByteBean 核心常量定义。
 *
 * @author ZIJIDELU
 */
public interface ByteBeanConstant {
    /** 调用器类名前缀。 */
    String INVOKER_NAME_PREFIX = "ByteBean";

    /**
     * 字段分片阈值：字段数超过此值时使用 VarHandle 而非字节码。
     * <p>
     * 字段访问器的 tableswitch 分支不含参数取参序列，暂无体积预算评分算法覆盖，
     * 阈值仍为固定数量上限。方法与构造器的降级判定已迁移至
     * {@link com.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore}。
     */
    int FIELD_SHARDING_THRESHOLD_VALUE = 500;
}
