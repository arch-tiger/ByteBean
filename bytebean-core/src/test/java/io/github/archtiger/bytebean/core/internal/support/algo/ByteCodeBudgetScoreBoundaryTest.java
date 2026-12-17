package io.github.archtiger.bytebean.core.internal.support.algo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ByteCodeBudgetScore} 极端边界测试（EB-001 ~ EB-007）。
 * <p>
 * 依据 {@code docs/core/测试用例/ByteCodeBudgetScore测试用例.md}，覆盖零输入、负数、整型极值、
 * 极大参数总量、非负性、精度与无参构造器场景。
 */
class ByteCodeBudgetScoreBoundaryTest {

    /**
     * EB-001：零输入仅由尾部兜底产生极小正数评分，且两域均不抛异常。
     */
    @Test
    void zeroInputsProduceMinimalPositiveScores() {
        double[] scores = assertDoesNotThrow(() -> new double[]{
                ByteCodeBudgetScore.methodByteCodeBudgetScore(0, 0),
                ByteCodeBudgetScore.constructorByteCodeBudgetScore(0, 0)
        });

        for (double score : scores) {
            assertTrue(score > 0.0, "尾部兜底应贡献正评分");
            assertTrue(score < 1.0, "评分应远低于预算边界");
        }
    }

    /**
     * EB-002：负数输入不在公开契约内被拦截，入口不得抛异常。
     * <p>
     * 文档明确负输入可能得到低于零的评分，此处只验证无异常与有限值，不约束正负。
     */
    @Test
    void negativeInputsDoNotThrow() {
        double negativeN = assertDoesNotThrow(() -> ByteCodeBudgetScore.methodByteCodeBudgetScore(-5, 10));
        double negativeSigmaK = assertDoesNotThrow(() -> ByteCodeBudgetScore.methodByteCodeBudgetScore(5, -10));

        assertFalse(Double.isNaN(negativeN));
        assertFalse(Double.isInfinite(negativeN));
        assertFalse(Double.isNaN(negativeSigmaK));
        assertFalse(Double.isInfinite(negativeSigmaK));
    }

    /**
     * EB-003：成员数取 int 上限时评分仍为有限正数且不抛异常，量级约 4×10^5。
     */
    @Test
    void integerMaxValueInputDoesNotOverflow() {
        double score = assertDoesNotThrow(
                () -> ByteCodeBudgetScore.methodByteCodeBudgetScore(Integer.MAX_VALUE, 0));

        assertFalse(Double.isNaN(score));
        assertFalse(Double.isInfinite(score));
        assertTrue(score > 1e5 && score < 1e6, "公开估算模型给出约 4.005×10^5 的有限正数");
    }

    /**
     * EB-004：1000 个方法、参数总量 254000 时评分远超预算且保持有限。
     */
    @Test
    void hugeSigmaKRemainsFinite() {
        double score = assertDoesNotThrow(
                () -> ByteCodeBudgetScore.methodByteCodeBudgetScore(1000, 254_000));

        assertFalse(Double.isNaN(score));
        assertFalse(Double.isInfinite(score));
        assertTrue(score > 1.0);
    }

    /**
     * EB-005：文档列出的正常语义输入边界组合下，两个入口评分均非负。
     */
    @Test
    void normalInputScoresAreNeverNegative() {
        int[] nValues = {0, 1, 1000};
        int[] sigmaKValues = {0, 1, 254_000};

        for (int n : nValues) {
            for (int sigmaK : sigmaKValues) {
                double methodScore = ByteCodeBudgetScore.methodByteCodeBudgetScore(n, sigmaK);
                double constructorScore = ByteCodeBudgetScore.constructorByteCodeBudgetScore(n, sigmaK);

                assertTrue(methodScore >= 0.0, "N=" + n + " ΣK=" + sigmaK + " 方法评分应非负");
                assertTrue(constructorScore >= 0.0, "N=" + n + " ΣK=" + sigmaK + " 构造器评分应非负");
            }
        }
    }

    /**
     * EB-006：安全区评分与按公开估算模型直接计算的结果一致，相对误差小于 1e-6。
     * <p>
     * 预算取设计规范登记的 58981 字节；分别覆盖方法域与构造器域的安全区输入。
     */
    @Test
    void scorePrecisionMatchesDirectModelComputation() {
        double methodDirect = (double) (53L + 11L * 400 + 10L * 3200) / 58981.0;
        double methodActual = ByteCodeBudgetScore.methodByteCodeBudgetScore(400, 3200);
        assertTrue(Math.abs(methodActual - methodDirect) / methodDirect < 1e-6);

        double constructorDirect = (double) (47L + 26L * 19 + 10L * 4560) / 58981.0;
        double constructorActual = ByteCodeBudgetScore.constructorByteCodeBudgetScore(19, 4560);
        assertTrue(Math.abs(constructorActual - constructorDirect) / constructorDirect < 1e-6);
    }

    /**
     * EB-007：20 个无参构造器的评分仅由尾部与分支基础贡献，远低于预算边界。
     */
    @Test
    void twentyNoArgConstructorsStillScoreWellUnderOne() {
        double score = ByteCodeBudgetScore.constructorByteCodeBudgetScore(20, 0);
        double direct = (double) (47L + 26L * 20) / 58981.0;

        assertTrue(Math.abs(score - direct) / direct < 1e-6);
        assertTrue(score > 0.0);
        assertTrue(score < 1.0);
    }
}
