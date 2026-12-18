package io.github.archtiger.bytebean.core.internal.bytecode.scenario;

import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOverThresholdEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ShardedFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.method.OverloadEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ShardedMethodEntity;
import io.github.archtiger.bytebean.core.internal.bytecode.constructor.ConstructorByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.internal.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.internal.invoker.method.MethodByteCodeInvoker;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分片生成机理测试（DF-001 ~ DF-002）。
 * <p>
 * 只验证「生成类是否真的拆分出分片叶子」，防止夹具规模已超阈值但分片被静默关闭；
 * 分片的对外行为由三域边界用例覆盖。
 */
class ShardingScenarioTest {

    /** 分片叶子统一命名前缀。 */
    private static final String LEAF_PREFIX = "bytebean$";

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
