package io.github.archtiger.bytebean.core.internal.support.model;

import io.github.archtiger.bytebean.core.fixtures.model.MethodGroupDeepBucketEntity;
import io.github.archtiger.bytebean.core.fixtures.model.MethodGroupEntity;
import io.github.archtiger.bytebean.core.fixtures.model.MethodGroupOrderEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link MethodGroup} 完整功能测试（FT-001 ~ FT-009）：分桶索引回指全量清单、全量索引连续唯一、
 * 桶内连续、桶内类型权重排序与空目标类型可判定。
 * <p>
 */
class MethodGroupTest {

    /**
     * FT-001：分桶列表中的方法索引都能回指 methodAllList 中的同一方法。
     */
    @Test
    void testMethodIndexUniqueness() {
        MethodGroup group = MethodGroup.of(MethodGroupEntity.class);
        assertTrue(group.ok());

        // 构建方法到索引的映射
        Set<Method> allMethods = new HashSet<>();
        MethodIdentify[] methodToIndexMap = new MethodIdentify[100]; // 简单映射

        // 首先从 methodAllList 收集所有方法及其索引
        for (MethodIdentify mi : group.methodAllList()) {
            allMethods.add(mi.access().method());
            methodToIndexMap[mi.index()] = mi;
        }

        // 验证所有特化列表中的方法索引与 methodAllList 一致
        verifyIndexConsistency(group.method0List(), "method0List", methodToIndexMap);
        verifyIndexConsistency(group.method1List(), "method1List", methodToIndexMap);
        verifyIndexConsistency(group.method2List(), "method2List", methodToIndexMap);
        verifyIndexConsistency(group.method3List(), "method3List", methodToIndexMap);
        verifyIndexConsistency(group.method4List(), "method4List", methodToIndexMap);
        verifyIndexConsistency(group.method5List(), "method5List", methodToIndexMap);
    }

    /**
     * 验证列表中所有方法的索引与主映射一致
     */
    private void verifyIndexConsistency(List<MethodIdentify> list, String listName, MethodIdentify[] methodToIndexMap) {
        for (MethodIdentify mi : list) {
            int index = mi.index();
            MethodIdentify reference = methodToIndexMap[index];
            if (reference == null) {
                fail(String.format("索引 %d 在列表 '%s' 中无效，不在 methodAllList 中", index, listName));
            }
            if (!reference.access().method().equals(mi.access().method())) {
                fail(String.format("索引 %d 在列表 '%s' 中对应的方法不一致，期望: %s，实际: %s",
                        index, listName, reference.access().method().getName(), mi.access().method().getName()));
            }
        }
    }

    /**
     * FT-002：methodAllList 的索引自 0 起连续无跳号。
     */
    @Test
    void testIndexContinuity() {
        MethodGroup group = MethodGroup.of(MethodGroupEntity.class);
        assertTrue(group.ok());

        List<MethodIdentify> allMethods = group.methodAllList();

        // 验证索引从0开始且连续
        for (int i = 0; i < allMethods.size(); i++) {
            MethodIdentify mi = allMethods.get(i);
            assertEquals(i, mi.index(),
                    String.format("methodAllList 中的索引不连续，期望 %d，实际 %d，方法: %s",
                            i, mi.index(), mi.access().method().getName()));
        }
    }

    /**
     * FT-003：无可访问方法的类型仍返回可判定的分组对象。
     */
    @Test
    void testEmptyClass() {
        MethodGroup group = MethodGroup.of(Object.class);
        // Object 声明的方法按契约不入索引，of(Object.class) 返回失败哨兵；入口仍需返回非 null
        assertNotNull(group, "MethodGroup 不应该为 null");
    }

    /**
     * FT-004：按参数个数分桶的数量符合目标类型声明。
     */
    @Test
    void testMethodClassification() {
        MethodGroup group = MethodGroup.of(MethodGroupEntity.class);
        assertTrue(group.ok());

        // 验证无参数方法（包括 returnInt, returnLong 等）
        assertTrue(group.method0List().size() >= 1, "至少有1个无参数方法");

        // 验证单参数方法
        assertTrue(group.method1List().size() >= 9, "至少有9个单参数方法");

        // 验证多参数方法
        assertTrue(group.method2List().size() >= 1, "至少有1个双参数方法");
        assertTrue(group.method3List().size() >= 1, "至少有1个三参数方法");
        assertTrue(group.method4List().size() >= 1, "至少有1个四参数方法");
        assertTrue(group.method5List().size() >= 1, "至少有1个五参数方法");
    }

    /**
     * FT-005：同名重载跨分桶与全量清单的索引一致。
     */
    @Test
    void testIndexConsistencyAcrossLists() {
        MethodGroup group = MethodGroup.of(MethodGroupEntity.class);

        // 找到 overloaded(int a) 方法（在 method1List 中）
        MethodIdentify overloadedInMethod1 = group.method1List().stream()
                .filter(mi -> mi.access().method().getName().equals("overloaded") && mi.access().method().getParameterCount() == 1)
                .findFirst()
                .orElseThrow();

        // 找到 overloaded(int, int) 方法（在 method2List 中）
        MethodIdentify overloadedInMethod2 = group.method2List().stream()
                .filter(mi -> mi.access().method().getName().equals("overloaded") && mi.access().method().getParameterCount() == 2)
                .findFirst()
                .orElseThrow();

        // 在 methodAllList 中找到相同的方法
        MethodIdentify sameMethod1InIdentifyList = group.methodAllList().stream()
                .filter(mi -> mi.access().method().equals(overloadedInMethod1.access().method()))
                .findFirst()
                .orElseThrow();

        MethodIdentify sameMethod2InIdentifyList = group.methodAllList().stream()
                .filter(mi -> mi.access().method().equals(overloadedInMethod2.access().method()))
                .findFirst()
                .orElseThrow();

        // 验证索引一致
        int index1 = overloadedInMethod1.index();
        int index2 = overloadedInMethod2.index();
        assertEquals(index1, sameMethod1InIdentifyList.index(),
                "方法在 method1List 和 methodAllList 中的索引应该一致");
        assertEquals(index2, sameMethod2InIdentifyList.index(),
                "方法在 method2List 和 methodAllList 中的索引应该一致");
    }

    /**
     * FT-006：各分桶内部索引连续无跳跃（tableswitch 连续段前提）。
     */
    @Test
    void testSpecializedGroupIndexContinuity() {
        MethodGroup group = MethodGroup.of(MethodGroupEntity.class);

        // 测试所有参数数量特化列表的索引是否连续
        assertIndexContinuity(group.method0List(), "method0List");
        assertIndexContinuity(group.method1List(), "method1List");
        assertIndexContinuity(group.method2List(), "method2List");
        assertIndexContinuity(group.method3List(), "method3List");
        assertIndexContinuity(group.method4List(), "method4List");
        assertIndexContinuity(group.method5List(), "method5List");
    }

    /**
     * 断言列表中的索引是否连续（无跳跃，但不一定从0开始）
     */
    private void assertIndexContinuity(List<MethodIdentify> list, String listName) {
        if (list.isEmpty()) {
            return;  // 空列表跳过
        }

        // 检查索引是否连续（无跳跃）
        if (list.size() == 1) {
            return;  // 单个元素肯定连续
        }

        int startIndex = list.get(0).index();
        for (int i = 0; i < list.size(); i++) {
            int actualIndex = list.get(i).index();
            int expected = startIndex + i;
            assertEquals(expected, actualIndex,
                    String.format("列表 '%s' 的第 %d 个元素索引不连续，期望 %d，实际 %d",
                            listName, i, expected, actualIndex));
        }
    }

    /**
     * FT-007：全局索引互不重复，最大索引等于方法数减一。
     */
    @Test
    void testGlobalIndexUniqueness() {
        MethodGroup group = MethodGroup.of(MethodGroupEntity.class);

        // 收集所有索引
        Set<Integer> allIndices = new HashSet<>();

        for (MethodIdentify mi : group.methodAllList()) {
            assertFalse(allIndices.contains(mi.index()),
                    String.format("全局索引 %d 重复，方法: %s", mi.index(), mi.access().method().getName()));
            allIndices.add(mi.index());
        }

        // 验证全局索引范围
        assertEquals(allIndices.size(), group.methodAllList().size(),
                "全局索引数量应该与方法数量一致");

        // 验证最大索引
        int maxIndex = allIndices.stream().max(Integer::compare).orElse(-1);
        assertEquals(group.methodAllList().size() - 1, maxIndex,
                "最大索引应该等于方法数量减1");
    }

    /**
     * FT-008：同一参数个数归类内按「参数类型 → 返回类型 → 视图顺序」排序。
     */
    @Test
    void testBucketTypeWeightOrder() {
        MethodGroup group = MethodGroup.of(MethodGroupOrderEntity.class);
        assertTrue(group.ok());

        List<MethodIdentify> zeroArg = group.method0List();
        assertBefore(zeroArg, "intFirst", "refFirst");
        assertBefore(zeroArg, "intSecond", "refSecond");
        assertEquals(viewNames(0, method -> method.getReturnType() == int.class),
                names(zeroArg, method -> method.getReturnType() == int.class),
                "0 参归类同返回类型应保持视图顺序");
        assertEquals(viewNames(0, method -> method.getReturnType() != int.class),
                names(zeroArg, method -> method.getReturnType() != int.class),
                "0 参归类同返回类型应保持视图顺序");

        List<MethodIdentify> oneArg = group.method1List();
        assertBefore(oneArg, "intToLong", "intToRef");
        assertBefore(oneArg, "intToRef", "longToRef");
        assertBefore(oneArg, "longToRef", "stringToRef");

        List<MethodIdentify> twoArg = group.method2List();
        assertBefore(twoArg, "twoIntRef", "twoRef");
        assertBefore(twoArg, "twoIntInt", "twoRef");
        assertEquals(viewNames(2, method -> method.getReturnType() == int.class),
                names(twoArg, method -> method.getReturnType() == int.class),
                "2 参归类同返回类型应保持视图顺序");
    }

    /**
     * FT-009：3~5 参归类与其余桶（>5 参）同样按返回类型权重排序。
     */
    @Test
    void testDeepBucketTypeWeightOrder() {
        MethodGroup group = MethodGroup.of(MethodGroupDeepBucketEntity.class);
        assertTrue(group.ok());
        assertBefore(group.method3List(), "threeInt", "threeRef");
        assertBefore(group.method4List(), "fourInt", "fourRef");
        assertBefore(group.method5List(), "fiveInt", "fiveRef");

        assertTrue(group.method5List().stream()
                        .noneMatch(identify -> identify.access().method().getParameterCount() == 6),
                "6 参方法不应进入 0~5 参归类");
        List<String> allNames = group.methodAllList().stream()
                .map(identify -> identify.access().method().getName())
                .toList();
        assertTrue(allNames.indexOf("sixInt") < allNames.indexOf("sixRef"),
                "其余桶应按返回类型权重排序");
    }

    private static List<String> names(List<MethodIdentify> list, Predicate<Method> filter) {
        return list.stream()
                .map(MethodIdentify::access)
                .map(access -> access.method())
                .filter(filter)
                .map(Method::getName)
                .toList();
    }

    private static List<String> viewNames(int parameterCount, Predicate<Method> filter) {
        return Arrays.stream(MethodGroupOrderEntity.class.getDeclaredMethods())
                .filter(method -> !Modifier.isStatic(method.getModifiers()))
                .filter(method -> method.getParameterCount() == parameterCount)
                .filter(filter)
                .map(Method::getName)
                .toList();
    }

    private static void assertBefore(List<MethodIdentify> list, String first, String second) {
        List<String> names = list.stream().map(mi -> mi.access().method().getName()).toList();
        int firstIndex = names.indexOf(first);
        int secondIndex = names.indexOf(second);
        assertTrue(firstIndex >= 0 && secondIndex >= 0, "两个方法都应位于同一归类：" + first + " / " + second);
        assertTrue(firstIndex < secondIndex, first + " 应排在 " + second + " 之前");
    }
}
