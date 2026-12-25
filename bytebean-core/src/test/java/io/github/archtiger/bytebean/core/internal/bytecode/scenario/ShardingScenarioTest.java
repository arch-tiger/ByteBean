package io.github.archtiger.bytebean.core.internal.bytecode.scenario;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOverThresholdEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorScoreEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import io.github.archtiger.bytebean.core.fixtures.field.AllFinalShardedFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.Field450Entity;
import io.github.archtiger.bytebean.core.fixtures.field.Field451Entity;
import io.github.archtiger.bytebean.core.fixtures.field.MixedFinalFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ShardedFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.method.OverloadEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ShardedMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ShardedPrimitiveMethodEntity;
import io.github.archtiger.bytebean.core.internal.bytecode.ShardingSupport;
import io.github.archtiger.bytebean.core.internal.bytecode.constructor.ConstructorByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分片生成机理与片宽决策测试（DF-001 ~ DF-008）。
 * <p>
 * 生成类用例只验证是否真的拆分出分片叶子与阈值处的路径选择；
 * 片宽决策用例直接驱动 {@link ShardingSupport#decide} 的输入回调，校验成本与属性覆盖规则。
 * 分片的对外行为由三域边界用例覆盖。
 */
class ShardingScenarioTest {

    /** 分片叶子统一命名前缀。 */
    private static final String LEAF_PREFIX = "bytebean$";

    /** 分片叶子允许出现的前缀集合。 */
    private static final List<String> LEAF_PREFIXES = List.of(
            "bytebean$fieldget$", "bytebean$fieldset$",
            "bytebean$p0$", "bytebean$p1$", "bytebean$gen$", "bytebean$prim$", "bytebean$ctor$");

    /**
     * DF-001：成员规模超内联阈值时，三域生成类都拆分出分片叶子。
     */
    @Test
    void df001OverThresholdClassesGenerateShardLeaves() {
        assertLeafPrefixes(generatedClass(FieldByteCodeInvoker.of(ShardedFieldEntity.class).orElse(null)),
                "bytebean$fieldget$", "bytebean$fieldset$");
        assertLeafPrefixes(generatedClass(MethodByteCodeInvoker.of(ShardedMethodEntity.class).orElse(null)),
                "bytebean$p0$", "bytebean$p1$", "bytebean$gen$");
        assertLeafPrefixes(ConstructorByteCodeInvokerGenerator.generateClass(
                        ConstructorOverThresholdEntity.class).orElseThrow(),
                "bytebean$ctor$");
    }

    /**
     * DF-002：成员规模未超阈值时不分片，生成类不含分片叶子。
     * <p>
     * 系统属性强制覆盖分片阈值时动态决策不生效，本用例不成立，直接跳过。
     */
    @Test
    void df002BelowThresholdClassesHaveNoShardLeaves() {
        Assumptions.assumeTrue(Integer.getInteger("bytebean.shard.threshold", -1) <= 0,
                "分片阈值被系统属性覆盖时跳过");
        assertNoLeaf(generatedClass(FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class).orElse(null)));
        assertNoLeaf(generatedClass(MethodByteCodeInvoker.of(OverloadEntity.class).orElse(null)));
        assertNoLeaf(ConstructorByteCodeInvokerGenerator.generateClass(
                ConstructorVisibilityEntity.class).orElseThrow());
    }

    /**
     * DF-003：get / set 独立决策——24 字段夹具 getter 单片体未超阈值、setter 超阈值；
     * 30 个全 final 字段夹具 getter 超阈值分片、setter 无可写字段只留兜底。
     */
    @Test
    void df003GetterAndSetterShardIndependently() {
        Assumptions.assumeTrue(Integer.getInteger("bytebean.shard.threshold", -1) <= 0,
                "分片阈值被系统属性覆盖时跳过");
        List<String> methodNames = declaredMethodNames(
                generatedClass(FieldByteCodeInvoker.of(MixedFinalFieldEntity.class).orElse(null)));
        assertTrue(methodNames.stream().anyMatch(name -> name.startsWith("bytebean$fieldset$")),
                "setter 单片体超阈值应分片，实际：" + methodNames);
        assertFalse(methodNames.stream().anyMatch(name -> name.startsWith("bytebean$fieldget$")),
                "getter 单片体未超阈值不应分片，实际：" + methodNames);

        List<String> allFinalMethodNames = declaredMethodNames(
                generatedClass(FieldByteCodeInvoker.of(AllFinalShardedFieldEntity.class).orElse(null)));
        assertTrue(allFinalMethodNames.stream().anyMatch(name -> name.startsWith("bytebean$fieldget$")),
                "全 final 夹具 getter 单片体超阈值应分片，实际：" + allFinalMethodNames);
        assertFalse(allFinalMethodNames.stream().anyMatch(name -> name.startsWith("bytebean$fieldset$")),
                "全 final 夹具无可写字段不应生成 set 叶子，实际：" + allFinalMethodNames);
    }

    /**
     * DF-004：字段数超过字节码收益上限（450）时整体回退句柄实现。
     */
    @Test
    void df004FieldCountOverHardLimitFallsBackToHandle() {
        assertNotNull(FieldByteCodeInvoker.of(Field450Entity.class).orElse(null), "450 字段应仍走字节码路径");
        assertTrue(FieldByteCodeInvoker.of(Field451Entity.class).isEmpty(), "451 字段应回退句柄实现");
    }

    /**
     * DF-005：构造器评分超阈值时主动降级，字节码生成返回空且聚合层仍可用。
     */
    @Test
    void df005ConstructorScoreOverThresholdFallsBack() {
        assertTrue(ConstructorByteCodeInvokerGenerator.generateClass(ConstructorScoreEntity.class).isEmpty(),
                "评分超阈值的构造器集合不应生成字节码");
        assertNotNull(ConstructorAccessors.of(ConstructorScoreEntity.class).orElseThrow());
    }

    /**
     * DF-006：基本类型零参定长入口单片体超阈值时拆分出独立分片叶子。
     */
    @Test
    void df006PrimitiveZeroArgEntryShardsWithOwnLeafPrefix() {
        assertLeafPrefixes(generatedClass(MethodByteCodeInvoker.of(ShardedPrimitiveMethodEntity.class).orElse(null)),
                "bytebean$p0$", "bytebean$gen$", "bytebean$prim$int$");
    }

    /**
     * DF-007：片宽选择优先 router ≤325，其次总展开成本最小，成本相同偏好叶子更少者。
     */
    @Test
    void df007ShiftSelectionPrefersRouterThenTotalCostThenFewerLeaves() {
        String routerDomain = "df007RouterPriority";
        String costDomain = "df007TotalCost";
        String tieDomain = "df007LeafCountTie";
        try {
            disableShardOverrides(routerDomain);
            disableShardOverrides(costDomain);
            disableShardOverrides(tieDomain);

            ShardingSupport.Decision routerPriority = ShardingSupport.decide(routerDomain, 10, () -> 400,
                    shift -> switch (shift) {
                        case 2 -> new ShardingSupport.LeafSummary(100, 100, 1);
                        case 3 -> new ShardingSupport.LeafSummary(100, 500, 1);
                        default -> new ShardingSupport.LeafSummary(400, 0, 0);
                    },
                    shift -> shift == 2 ? 400 : (shift == 3 ? 300 : 0));
            assertTrue(routerPriority.shouldShard);
            assertEquals(3, routerPriority.shift, "router 合规候选应优先于 router 超限但成本更低的候选");

            ShardingSupport.Decision lowerCost = ShardingSupport.decide(costDomain, 10, () -> 400,
                    shift -> switch (shift) {
                        case 2 -> new ShardingSupport.LeafSummary(310, 600, 2);
                        case 3 -> new ShardingSupport.LeafSummary(310, 700, 1);
                        default -> new ShardingSupport.LeafSummary(400, 0, 0);
                    },
                    shift -> shift == 2 || shift == 3 ? 100 : 0);
            assertTrue(lowerCost.shouldShard);
            assertEquals(2, lowerCost.shift, "应选择 router + 叶子总和 + 叶子调用开销最小者");

            ShardingSupport.Decision fewerLeaves = ShardingSupport.decide(tieDomain, 10, () -> 400,
                    shift -> switch (shift) {
                        case 2 -> new ShardingSupport.LeafSummary(300, 600, 2);
                        case 3 -> new ShardingSupport.LeafSummary(300, 596, 1);
                        default -> new ShardingSupport.LeafSummary(400, 0, 0);
                    },
                    shift -> shift == 2 ? 100 : (shift == 3 ? 120 : 0));
            assertTrue(fewerLeaves.shouldShard);
            assertEquals(3, fewerLeaves.shift, "总展开成本相同时应选择叶子更少的片宽");
        } finally {
            clearShardOverrides(routerDomain);
            clearShardOverrides(costDomain);
            clearShardOverrides(tieDomain);
        }
    }

    /**
     * DF-008：显式正片宽在单片体超阈值时直接生效且不评估候选；未超阈值或成员数 ≤1 时不触发分片。
     */
    @Test
    void df008ExplicitShiftOverrideSkipsCandidateEvaluation() {
        String domain = "df008ShiftOverride";
        try {
            System.setProperty("bytebean.shard." + domain + ".threshold", "-1");
            System.setProperty("bytebean.shard." + domain + ".shift", "3");
            AtomicInteger callbackCalls = new AtomicInteger();
            ShardingSupport.Decision forced = ShardingSupport.decide(domain, 10, () -> 400,
                    shift -> {
                        callbackCalls.incrementAndGet();
                        return new ShardingSupport.LeafSummary(100, 100, 1);
                    },
                    shift -> {
                        callbackCalls.incrementAndGet();
                        return 100;
                    });
            assertTrue(forced.shouldShard);
            assertEquals(3, forced.shift);
            assertEquals(0, callbackCalls.get(), "显式片宽应直接采用，不评估叶子与 router 候选");

            ShardingSupport.Decision singleMember = ShardingSupport.decide(domain, 1, () -> 400,
                    shift -> {
                        callbackCalls.incrementAndGet();
                        return new ShardingSupport.LeafSummary(100, 100, 1);
                    },
                    shift -> {
                        callbackCalls.incrementAndGet();
                        return 100;
                    });
            assertFalse(singleMember.shouldShard);
            assertEquals(0, callbackCalls.get());

            ShardingSupport.Decision belowThreshold = ShardingSupport.decide(domain, 10, () -> 300,
                    shift -> {
                        callbackCalls.incrementAndGet();
                        return new ShardingSupport.LeafSummary(100, 100, 1);
                    },
                    shift -> {
                        callbackCalls.incrementAndGet();
                        return 100;
                    });
            assertFalse(belowThreshold.shouldShard);
            assertEquals(0, callbackCalls.get());
        } finally {
            clearShardOverrides(domain);
        }
    }

    private static void disableShardOverrides(String domain) {
        System.setProperty("bytebean.shard." + domain + ".threshold", "-1");
        System.setProperty("bytebean.shard." + domain + ".shift", "-1");
    }

    private static void clearShardOverrides(String domain) {
        System.clearProperty("bytebean.shard." + domain + ".threshold");
        System.clearProperty("bytebean.shard." + domain + ".shift");
    }

    private static Class<?> generatedClass(Object invoker) {
        assertNotNull(invoker);
        return invoker.getClass();
    }

    private static void assertLeafPrefixes(Class<?> generatedClass, String... prefixes) {
        List<String> methodNames = declaredMethodNames(generatedClass);
        for (String prefix : prefixes) {
            assertTrue(methodNames.stream().anyMatch(name -> name.startsWith(prefix)),
                    "应生成 " + prefix + " 叶子，实际：" + methodNames);
        }
        List<String> unknown = methodNames.stream()
                .filter(name -> name.startsWith(LEAF_PREFIX))
                .filter(name -> LEAF_PREFIXES.stream().noneMatch(name::startsWith))
                .toList();
        assertTrue(unknown.isEmpty(), "出现未登记的分片叶子：" + unknown);
    }

    private static void assertNoLeaf(Class<?> generatedClass) {
        List<String> methodNames = declaredMethodNames(generatedClass);
        assertFalse(methodNames.isEmpty());
        assertTrue(methodNames.stream().noneMatch(name -> name.startsWith(LEAF_PREFIX)),
                "未超阈值不应分片，实际：" + methodNames);
    }

    private static List<String> declaredMethodNames(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toList();
    }
}
