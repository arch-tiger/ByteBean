package io.github.archtiger.bytebean.core.internal.support.algo;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ByteCodeBudgetScore} 完整功能测试（FT-001 ~ FT-007、FT-009）。
 * <p>
 * 依据 {@code docs/core/测试用例/ByteCodeBudgetScore测试用例.md}。
 */
class ByteCodeBudgetScoreTest {

    /**
     * FT-001：典型安全区输入返回文档约定的正小数，且不超过预算边界。
     */
    @Test
    void methodScoreTypicalSafeZone() {
        double actual = ByteCodeBudgetScore.methodByteCodeBudgetScore(400, 3200);

        assertEquals(0.618, actual, 0.001);
        assertTrue(actual > 0.0);
        assertTrue(actual <= 1.0);
    }

    /**
     * FT-002：临界区输入返回略大于 1.0 的评分，越过预算边界。
     */
    @Test
    void methodScoreCriticalZoneAboveBudget() {
        double actual = ByteCodeBudgetScore.methodByteCodeBudgetScore(400, 5600);

        assertEquals(1.025, actual, 0.001);
        assertTrue(actual > 1.0);
    }

    /**
     * FT-003：构造器典型安全区输入返回文档约定的正小数，且不超过预算边界。
     */
    @Test
    void constructorScoreTypicalSafeZone() {
        double actual = ByteCodeBudgetScore.constructorByteCodeBudgetScore(19, 4560);

        assertEquals(0.782, actual, 0.001);
        assertTrue(actual > 0.0);
        assertTrue(actual <= 1.0);
    }

    /**
     * FT-004：按公开估算模型构造恰好命中预算的整数组合，两域评分均为 1.0。
     * <p>
     * 预算取设计规范登记的 58981 字节（65535 × 0.9 取整）；方法域取 (8, 5884)，
     * 构造器域取 (4, 5883)，使估算体积分别等于预算。
     */
    @Test
    void scoreExactlyOneWhenEstimateEqualsBudget() {
        double methodScore = ByteCodeBudgetScore.methodByteCodeBudgetScore(8, 5884);
        double constructorScore = ByteCodeBudgetScore.constructorByteCodeBudgetScore(4, 5883);

        assertEquals(1.0, methodScore, 0.0001);
        assertEquals(1.0, constructorScore, 0.0001);
    }

    /**
     * FT-005：固定参数总量增大方法数、再固定方法数增大参数总量，评分严格递增。
     */
    @Test
    void scoreIsStrictlyMonotonicInNAndSigmaK() {
        double first = ByteCodeBudgetScore.methodByteCodeBudgetScore(100, 1000);
        double second = ByteCodeBudgetScore.methodByteCodeBudgetScore(200, 1000);
        double third = ByteCodeBudgetScore.methodByteCodeBudgetScore(200, 2000);

        assertTrue(first < second, "固定 ΣK=1000，N 增大评分应递增");
        assertTrue(second < third, "固定 N=200，ΣK 增大评分应递增");
    }

    /**
     * FT-006：相同 (N, ΣK) 下构造器评分高于方法评分。
     */
    @Test
    void constructorScoreGreaterThanMethodScoreForSameInput() {
        double methodScore = ByteCodeBudgetScore.methodByteCodeBudgetScore(100, 2000);
        double constructorScore = ByteCodeBudgetScore.constructorByteCodeBudgetScore(100, 2000);

        assertTrue(constructorScore > methodScore);
    }

    /**
     * FT-007：静态工具类无公共构造器，公共反射接口枚举结果为空且无参查找抛异常。
     */
    @Test
    void noPublicConstructor() {
        assertEquals(0, ByteCodeBudgetScore.class.getConstructors().length);
        assertThrows(NoSuchMethodException.class,
                () -> ByteCodeBudgetScore.class.getConstructor());
    }

    /**
     * FT-009：评分仅由输入决定，重复与交错调用结果一致，不产生可观察状态。
     * <p>
     * 同时核对公开 API 一致性检查项 CHK-1（两个入口均为 static）与 CHK-4（无 public 可变字段）；
     * 签名匹配（CHK-2）由各用例的直接调用覆盖。
     */
    @Test
    void scoreHasNoStateOrStrategyDecision() throws ReflectiveOperationException {
        int[][] inputs = {{400, 3200}, {8, 5884}, {400, 5600}};
        double[] firstRound = new double[inputs.length];

        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < inputs.length; i++) {
                double score = ByteCodeBudgetScore.methodByteCodeBudgetScore(inputs[i][0], inputs[i][1]);
                if (round == 0) {
                    firstRound[i] = score;
                } else {
                    assertEquals(firstRound[i], score, "同一输入重复计算应得到完全一致的评分");
                }
            }
        }
        assertTrue(firstRound[0] > 0.0 && firstRound[0] <= 1.0, "安全区评分应落在预算内");
        assertEquals(1.0, firstRound[1], 0.0001);
        assertTrue(firstRound[2] > 1.0, "超预算区评分应越过预算边界");

        // 交错调用后复算，确认评分不记录历史状态
        assertEquals(firstRound[0], ByteCodeBudgetScore.methodByteCodeBudgetScore(400, 3200));
        assertEquals(firstRound[1], ByteCodeBudgetScore.methodByteCodeBudgetScore(8, 5884));
        assertEquals(firstRound[2], ByteCodeBudgetScore.methodByteCodeBudgetScore(400, 5600));

        double constructorScore = ByteCodeBudgetScore.constructorByteCodeBudgetScore(100, 2000);
        assertEquals(constructorScore, ByteCodeBudgetScore.constructorByteCodeBudgetScore(100, 2000));

        Method methodEntry = ByteCodeBudgetScore.class.getMethod("methodByteCodeBudgetScore", int.class, int.class);
        Method constructorEntry = ByteCodeBudgetScore.class.getMethod("constructorByteCodeBudgetScore", int.class, int.class);
        assertTrue(Modifier.isStatic(methodEntry.getModifiers()));
        assertTrue(Modifier.isStatic(constructorEntry.getModifiers()));

        for (Field field : ByteCodeBudgetScore.class.getFields()) {
            assertTrue(Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers()),
                    "不应暴露 public 可变字段");
        }
    }
}
