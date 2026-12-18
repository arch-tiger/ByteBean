package io.github.archtiger.bytebean.core.internal.bytecode.scenario;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOverThresholdEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorScoreEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.Field450Entity;
import io.github.archtiger.bytebean.core.fixtures.field.Field451Entity;
import io.github.archtiger.bytebean.core.fixtures.field.MixedFinalFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ShardedFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.method.OverloadEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ShardedMethodEntity;
import io.github.archtiger.bytebean.core.internal.bytecode.constructor.ConstructorByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分片生成机理测试（DF-001 ~ DF-005）。
 * <p>
 * 只验证「生成类是否真的拆分出分片叶子」与「阈值处的路径选择」，防止夹具规模已超阈值但分片被静默关闭；
 * 分片的对外行为由三域边界用例覆盖。
 */
class ShardingScenarioTest {

    /** 分片叶子统一命名前缀。 */
    private static final String LEAF_PREFIX = "bytebean$";

    /** 分片叶子允许出现的前缀集合。 */
    private static final List<String> LEAF_PREFIXES = List.of(
            "bytebean$fieldget$", "bytebean$fieldset$",
            "bytebean$p0$", "bytebean$p1$", "bytebean$gen$", "bytebean$ctor$");

    /**
     * DF-001：成员规模超内联阈值时，三域生成类都拆分出分片叶子。
     */
    @Test
    void df001OverThresholdClassesGenerateShardLeaves() {
        assertLeafPrefixes(generatedClass(FieldByteCodeInvoker.of(ShardedFieldEntity.class)),
                "bytebean$fieldget$", "bytebean$fieldset$");
        assertLeafPrefixes(generatedClass(MethodByteCodeInvoker.of(ShardedMethodEntity.class)),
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
        assertNoLeaf(generatedClass(FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class)));
        assertNoLeaf(generatedClass(MethodByteCodeInvoker.of(OverloadEntity.class)));
        assertNoLeaf(ConstructorByteCodeInvokerGenerator.generateClass(
                ConstructorVisibilityEntity.class).orElseThrow());
    }

    /**
     * DF-003：get / set 独立决策——30 字段夹具 getter 单片体未超阈值、setter 超阈值，只生成 set 叶子。
     */
    @Test
    void df003GetterAndSetterShardIndependently() {
        Assumptions.assumeTrue(Integer.getInteger("bytebean.shard.threshold", -1) <= 0,
                "分片阈值被系统属性覆盖时跳过");
        List<String> methodNames = declaredMethodNames(
                generatedClass(FieldByteCodeInvoker.of(MixedFinalFieldEntity.class)));
        assertTrue(methodNames.stream().anyMatch(name -> name.startsWith("bytebean$fieldset$")),
                "setter 单片体超阈值应分片，实际：" + methodNames);
        assertFalse(methodNames.stream().anyMatch(name -> name.startsWith("bytebean$fieldget$")),
                "getter 单片体未超阈值不应分片，实际：" + methodNames);
    }

    /**
     * DF-004：字段数超过字节码收益上限（450）时整体回退句柄实现。
     */
    @Test
    void df004FieldCountOverHardLimitFallsBackToHandle() {
        assertNotNull(FieldByteCodeInvoker.of(Field450Entity.class), "450 字段应仍走字节码路径");
        assertNull(FieldByteCodeInvoker.of(Field451Entity.class), "451 字段应回退句柄实现");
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
