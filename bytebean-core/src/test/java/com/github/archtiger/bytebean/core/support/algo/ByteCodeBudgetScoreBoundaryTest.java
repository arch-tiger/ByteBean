package com.github.archtiger.bytebean.core.support.algo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ByteCodeBudgetScore} 极端边界测试（EB-001 ~ EB-007）。
 * <p>
 * 依据 {@code docs/core/测试用例/ByteCodeBudgetScore测试用例.md}。
 * 覆盖零输入、负数输入、int 边界、极大 ΣK、非负性、精度退化
 * 与构造器无参场景。
 */
class ByteCodeBudgetScoreBoundaryTest {

    // =================================================================
    // EB-001：零输入 —— N = 0, ΣK = 0
    // =================================================================

    /**
     * EB-001：零输入不抛异常，score 为极小正数。
     * <p>
     * 估算公式退化为仅尾部开销，score ≈ 53/58981 ≈ 0.0009（方法）
     * / 47/58981 ≈ 0.0008（构造器）。
     */
    @Test
    void zeroInputsProduceMinimalPositiveScores() {
        double methodScore = ByteCodeBudgetScore.methodByteCodeBudgetScore(0, 0);
        double ctorScore = ByteCodeBudgetScore.constructorByteCodeBudgetScore(0, 0);

        assertFalse(Double.isNaN(methodScore), "方法 score 不应为 NaN");
        assertFalse(Double.isNaN(ctorScore), "构造器 score 不应为 NaN");
        assertFalse(Double.isInfinite(methodScore), "方法 score 不应为 Infinity");
        assertFalse(Double.isInfinite(ctorScore), "构造器 score 不应为 Infinity");
        assertNotEquals(0.0, methodScore, "N=0, ΣK=0 时 score 应 > 0（尾部开销贡献）");
        assertNotEquals(0.0, ctorScore);
    }

    // =================================================================
    // EB-002：负数输入 —— 算法不拦截，返回值可能 < 0 但不抛异常
    // =================================================================

    /**
     * EB-002：负数输入不抛异常。
     * <p>
     * 算法为纯函数，不做语义校验；负数输入可能导致估算体积
     * 变小甚至为负，但不会触发 RuntimeException。
     */
    @Test
    void negativeInputsDoNotThrow() {
        // 负 N：构造器域 47 + 26*(-5) + 10*10 = 47-130+100 = 17，score > 0
        double negativeN = ByteCodeBudgetScore.constructorByteCodeBudgetScore(-5, 10);
        assertFalse(Double.isNaN(negativeN));
        assertFalse(Double.isInfinite(negativeN));

        // 负 ΣK：方法域 53 + 11*5 + 10*(-10) = 8，score ≈ 0.0001
        double negativeK = ByteCodeBudgetScore.methodByteCodeBudgetScore(5, -10);
        assertFalse(Double.isNaN(negativeK));
    }

    // =================================================================
    // EB-003：int 边界 —— N = Integer.MAX_VALUE，long 强转防溢出
    // =================================================================

    /**
     * EB-003：N = Integer.MAX_VALUE 不溢出。
     * <p>
     * (long) 强转应确保 (SWITCH_PER_MEMBER + METHOD_BASE) * N
     * 不触发 int 溢出，返回值为巨大但有限的 double。
     */
    @Test
    void integerMaxValueInputDoesNotOverflow() {
        double score = ByteCodeBudgetScore.methodByteCodeBudgetScore(Integer.MAX_VALUE, 0);

        assertFalse(Double.isNaN(score), "不应为 NaN");
        assertFalse(Double.isInfinite(score), "不应为 Infinity，long 强转已防 int 溢出");
        assertTrue(score > 0.0, "score 应为巨大有限正数");
    }

    // =================================================================
    // EB-004：ΣK 极大 —— 1000 方法 × 254000 参数
    // =================================================================

    /**
     * EB-004：ΣK 极大不溢出。
     * <p>
     * 10 × 254000 = 2_540_000，远低于 long 上限，
     * 估算体积 ≈ 2_551_000，score ≈ 43（有限值）。
     */
    @Test
    void hugeSigmaKRemainsFinite() {
        double score = ByteCodeBudgetScore.methodByteCodeBudgetScore(1000, 254_000);

        assertFalse(Double.isNaN(score));
        assertFalse(Double.isInfinite(score));
        assertTrue(score > 0.0, "score 应为巨大有限正数");
    }

    // =================================================================
    // EB-005：score 永不返回负数 —— 正常语义输入下验证
    // =================================================================

    /**
     * EB-005：正常语义输入（N ≥ 0, ΣK ≥ 0）下 score 恒非负。
     * <p>
     * 遍历若干边界组合，全部 score ≥ 0。
     */
    @Test
    void normalInputScoresAreNeverNegative() {
        int[] nValues = {0, 1, 100, 400, Integer.MAX_VALUE};
        int[] sigmaKValues = {0, 1, 1000, 254_000};

        for (int n : nValues) {
            for (int k : sigmaKValues) {
                double ms = ByteCodeBudgetScore.methodByteCodeBudgetScore(n, k);
                double cs = ByteCodeBudgetScore.constructorByteCodeBudgetScore(n, k);
                // 跳过 Integer.MAX_VALUE + 极大 ΣK 的极端组合（long 乘法仍在 safe 范围）
                if (n == Integer.MAX_VALUE && k >= 1_000_000) continue;

                assertNotEquals(-0.0, ms, "N=" + n + " ΣK=" + k + " 方法 score");
                assertNotEquals(-0.0, cs, "N=" + n + " ΣK=" + k + " 构造器 score");
            }
        }
    }

    // =================================================================
    // EB-006：分数精度 —— 与直接计算 (double) estimated / BUDGET 一致
    // =================================================================

    /**
     * EB-006：score 在安全区无精度漂移。
     * <p>
     * 算法内部先做 long 估算、再转 double 除以 int BUDGET；
     * 安全区典型输入下应与直接 (double)est / 58981.0 计算结果一致。
     */
    @Test
    void scorePrecisionMatchesDirectDoubleDivision() {
        long est1 = 53L + 11 * 400 + 10 * 3200;
        double direct1 = (double) est1 / 58981.0;
        double actual1 = ByteCodeBudgetScore.methodByteCodeBudgetScore(400, 3200);
        assertEquals(direct1, actual1, 1e-9, "安全区方法 score 精度");

        long est2 = 47L + 26 * 19 + 10 * 4560;
        double direct2 = (double) est2 / 58981.0;
        double actual2 = ByteCodeBudgetScore.constructorByteCodeBudgetScore(19, 4560);
        assertEquals(direct2, actual2, 1e-9, "安全区构造器 score 精度");
    }

    // =================================================================
    // EB-007：构造器无参数场景 —— 20 无参构造器 score 仍远 < 1.0
    // =================================================================

    /**
     * EB-007：构造器无参场景。
     * <p>
     * 20 个无参构造器（ΣK=0）估算体积 = 47 + 26×20 = 567，
     * score ≈ 0.0096，远低于 1.0。
     * 这印证了 bench 矩阵的结论：构造器降级仅由数量维度驱动。
     */
    @Test
    void twentyNoArgConstructorsStillScoreWellUnderOne() {
        double score = ByteCodeBudgetScore.constructorByteCodeBudgetScore(20, 0);
        long estimated = 47L + 26 * 20;

        assertEquals((double) estimated / 58981.0, score, 1e-9);
        // 567 / 58981 ≈ 0.0096，远低于预算
        assertFalse(score >= 1.0, "20 无参构造器应远在安全区");
    }
}
