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
     * 按木桶理论取读 / 写两条路径中先触性能拐点者：JMH 用例 PF-006 实测读路径在 N ≤ 500 内无拐点，
     * 写路径在 N ∈ (465, 470) 越过 JIT 编译上限后退化为解释执行，故阈值取下界 465。
     * 字段访问器没有可变的每成员参数维度，仍以固定数量上限表达；
     * 方法与构造器的降级判定已迁移至
     * {@link com.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore}。
     */
    int FIELD_SHARDING_THRESHOLD_VALUE = 465;

    /**
     * 字节码降级评分阈值：方法 / 构造器体积预算评分超过此值时主动回退到 Handle 路径。
     * <p>
     * 取值来自 JMH 用例 PF-004 / PF-005 实测的性能交叉点下沿：score 超过约 0.13 后，
     * 生成的最宽分派方法体体积超过约 8KB，JIT 不再编译该方法，调用退化为解释执行，
     * 比 Handle 回退路径慢一个数量级以上。该值小于 {@code 1.0} 的 65535 字节硬预算边界，
     * 后者仍由 {@link com.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore}
     * 的分母体现，仅作生成可行性兜底，不再作为性能判定线。
     */
    double BYTE_CODE_BUDGET_SCORE_THRESHOLD = 0.13;
}
