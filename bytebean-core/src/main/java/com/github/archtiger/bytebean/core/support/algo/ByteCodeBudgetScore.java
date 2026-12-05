package com.github.archtiger.bytebean.core.support.algo;

/**
 * 字节码体积预算评分算法（ByteCode Budget Score）。
 * <p>
 * 以「成员数量」与「参数数量」两个维度为入参，得出一个无量纲评分 score，
 * 表示最宽分派方法体相对 JVM 预算（65535 × 0.9）的体积占比：{@code score = 1.0} 即预算边界。
 * 实际降级阈值由
 * {@link com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant#BYTE_CODE_BUDGET_SCORE_THRESHOLD}
 * 给出，该值由 JMH 性能交叉点校准且低于 1.0；本类只负责评分，不持有判定阈值。
 * <p>
 * <b>物理模型</b>
 * 方法 / 构造器访问器中体积最大的分派方法体（invoke / newInstance 全量 tableswitch 分派）
 * 由三部分构成：
 * <ol>
 *   <li>tableswitch 指令开关表：固定头 + 每分支 4 字节 offset 表项；</li>
 *   <li>每个成员分支的基础指令：装载实例、发起调用、处理返回值
 *       （构造器还含 new/dup 与参数数量校验块）；</li>
 *   <li>每个参数的取参指令序列：aload 数组 + pushInt 下标 + aaload + checkcast + 拆箱调用。</li>
 * </ol>
 * 因此估算体积 = 尾部兜底 + (开关表项 + 分支基础) × 成员数 + 每参数成本 × 总参数数，
 * 「数量 × 参数」通过「分支 × 宽度」的乘积结构自然耦合：少量多参与多量少参都会推高评分。
 * <p>
 * <b>硬约束依据</b>
 * JVM ClassFile 规范中 {@code code_length} 为 u2，单方法体上限 65535 字节；
 * 超限时 ASM 在收尾阶段抛出 "Method code too large!"，core 只能被动降级并浪费一次完整生成。
 * 本算法以 65535 × 安全系数（0.9）作为预算，把被动降级提前为主动判定。
 * <p>
 * <b>常量建模策略</b>
 * 所有估算常量按指令序列的「保守上界」取值，保证算法永远不会低估真实体积：
 * <ul>
 *   <li>每参数 10 字节对应 primitive 拆箱路径；引用参数实际仅 7 字节，方向保守；</li>
 *   <li>构造器分支基础 22 字节按「有参数 + 校验块」上界建模；无参构造器真实仅 8 字节；</li>
 *   <li>安全系数 0.9 吸收装箱、invokeinterface、尾部对齐等有界偏差（≈ 6554 字节余量）。</li>
 * </ul>
 * <p>
 * <b>唯一低估来源与边界</b>
 * 参数下标大于 127 时，pushInt 指令从 BIPUSH（2 字节）切换为 SIPUSH（3 字节），
 * 每参数低估 1 字节；受 JVM 单方法 254 参数上限约束，低估总量 ≤ 约 2850 字节，
 * 被安全系数余量完全覆盖，score ≤ 1.0 的安全区判定仍然健全。
 *
 * @author ByteBean Dev
 */
public final class ByteCodeBudgetScore {

    /**
     * JVM 单方法体字节码上限（ClassFile 规范 code_length 为 u2）。
     */
    private static final int JVM_METHOD_CODE_LIMIT = 65_535;

    /**
     * 安全系数：吸收估算常量与真实指令序列的偏差
     * （如 primitive 返回值装箱 +3 字节/分支、接口方法 invokeinterface +2 字节/分支），
     * 避免 score ≈ 1.0 的组合在临界处失败。
     */
    private static final double SAFETY_FACTOR = 0.9;

    /**
     * 字节码体积预算（字节）= JVM 上限 × 安全系数，score 的分母。
     */
    private static final int CODE_SIZE_BUDGET_BYTES = (int) (JVM_METHOD_CODE_LIMIT * SAFETY_FACTOR);

    /**
     * tableswitch 每个分支的 offset 表项宽度（4 字节）。
     */
    private static final int SWITCH_PER_MEMBER_BYTES = 4;

    /**
     * 每个参数的取参指令成本，按 primitive 上界建模：aload_3(1) + pushInt(2) + aaload(1)
     * + checkcast(3) + 拆箱调用(3) = 10 字节。
     * <p>
     * 实测校准：引用类型参数仅走 checkcast（7 字节/参数），primitive 参数多一次拆箱调用（10 字节）。
     * 算法按 10 字节上界估算，保证对任意参数类型组合（7~10 字节）都不会低估体积。
     * <p>
     * 唯一的低估来源：参数下标 &gt; 127 时 pushInt 用 SIPUSH（3 字节），每参数低估 1 字节；
     * 受 JVM 单方法 254 参数上限约束，低估总量 ≤ 约 2850 字节，
     * 被安全系数余量（65535 - 58981 = 6554 字节）完全覆盖，安全区判定仍然健全。
     */
    private static final int PARAM_COST_BYTES = 10;

    /**
     * 方法侧尾部开销：前置强转(7) + tableswitch 指令头(16) + default 分支异常兜底(≈30) = 53 字节。
     * 由实测边界回归校准（估算体积 ≈ 真实体积，偏差 &lt; 1%）。
     */
    private static final int METHOD_TAIL_BYTES = 53;

    /**
     * 方法侧每分支基础指令：aload 实例(2) + invokevirtual(3) + void 返回压 null(1) + areturn(1) = 7 字节。
     * primitive 返回值的装箱 +3 由安全系数吸收。由实测边界回归校准。
     */
    private static final int METHOD_MEMBER_BASE_BYTES = 7;

    /**
     * 构造器侧尾部开销：iload 索引(1) + tableswitch 指令头(16) + default 分支异常兜底(≈30) = 47 字节。
     */
    private static final int CONSTRUCTOR_TAIL_BYTES = 47;

    /**
     * 构造器侧每分支基础指令：new(3) + dup(1) + 参数数量校验块(14) + invokespecial(3) + areturn(1) = 22 字节。
     * 无参构造器无校验块（真实 8 字节），本常量按有参上界取值，方向保守。
     */
    private static final int CONSTRUCTOR_MEMBER_BASE_BYTES = 22;

    private ByteCodeBudgetScore() {
        // 纯工具类，禁止实例化
    }

    // =============================================================================================
    // 估算方法（内部使用）
    // =============================================================================================

    /**
     * 估算方法访问器最宽分派方法体（{@code invoke(int, Object, Object...)} 全量分派）的字节码体积。
     */
    private static long estimateMethodCodeBytes(int methodCount, int totalParamCount) {
        return METHOD_TAIL_BYTES
                + (SWITCH_PER_MEMBER_BYTES + METHOD_MEMBER_BASE_BYTES) * (long) methodCount
                + PARAM_COST_BYTES * (long) totalParamCount;
    }

    /**
     * 估算构造器访问器最宽分派方法体（{@code newInstance(int, Object...)} 全量分派）的字节码体积。
     */
    private static long estimateConstructorCodeBytes(int constructorCount, int totalParamCount) {
        return CONSTRUCTOR_TAIL_BYTES
                + (SWITCH_PER_MEMBER_BYTES + CONSTRUCTOR_MEMBER_BASE_BYTES) * (long) constructorCount
                + PARAM_COST_BYTES * (long) totalParamCount;
    }

    // =============================================================================================
    // 对外契约：两个公开评分入口
    // =============================================================================================

    /**
     * 计算方法维度的字节码体积预算评分。
     * <p>
     * score = 估算体积 / 体积预算，{@code score = 1.0} 对应 65535 × 0.9 预算边界。
     * 是否降级由调用方按 {@code ByteBeanConstant.BYTE_CODE_BUDGET_SCORE_THRESHOLD} 判定，
     * 本方法只返回评分，不承担策略选择。
     *
     * @param methodCount     方法数量
     * @param totalParamCount 所有方法的参数个数总和（Σ 每方法参数数）
     * @return 体积预算评分；数值越大表示分派方法体越接近 JVM 硬上限
     */
    public static double methodByteCodeBudgetScore(int methodCount, int totalParamCount) {
        return (double) estimateMethodCodeBytes(methodCount, totalParamCount) / CODE_SIZE_BUDGET_BYTES;
    }

    /**
     * 计算构造器维度的字节码体积预算评分。
     * <p>
     * 评分口径与方法维度一致，{@code score = 1.0} 对应 65535 × 0.9 预算边界；
     * 降级判定由调用方按 {@code ByteBeanConstant.BYTE_CODE_BUDGET_SCORE_THRESHOLD} 执行。
     *
     * @param constructorCount 构造器数量
     * @param totalParamCount  所有构造器的参数个数总和（Σ 每构造器参数数）
     * @return 体积预算评分；数值越大表示分派方法体越接近 JVM 硬上限
     */
    public static double constructorByteCodeBudgetScore(int constructorCount, int totalParamCount) {
        return (double) estimateConstructorCodeBytes(constructorCount, totalParamCount) / CODE_SIZE_BUDGET_BYTES;
    }
}
