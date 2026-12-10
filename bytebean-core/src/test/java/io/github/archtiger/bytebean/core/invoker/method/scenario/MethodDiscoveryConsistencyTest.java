package io.github.archtiger.bytebean.core.invoker.method.scenario;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.fixtures.method.BridgeEntity;
import io.github.archtiger.bytebean.core.fixtures.method.DefaultMethodImplEntity;
import io.github.archtiger.bytebean.core.fixtures.method.DefaultMethodOverrideEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodGrandChildEntity;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.model.MethodAccessMeta;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 方法发现入口与反射基准在继承链、接口默认方法和桥接方法上的一致性对照。
 */
class MethodDiscoveryConsistencyTest {

    /**
     * DF-001：三层继承链上方法集合与反射基准一致，同签名只保留最靠近目标的声明。
     */
    @Test
    void df001InheritanceChainDiscoveryConsistency() {
        Class<?> target = MethodGrandChildEntity.class;
        Set<String> expected = reflectedMethods(target);

        assertEquals(expected, discoveredMethods(target));
        assertEquals(expected, indexedMethods(target));

        MethodAccessors accessors = accessors(target);
        int parentPublic = accessors.getMethodIndexByNameAndParamTypes("parentPublic");
        assertTrue(parentPublic >= 0);
        assertEquals("child-override-parentPublic", accessors.invoke(parentPublic, new MethodGrandChildEntity()));
        assertEquals(-1, accessors.getMethodIndexByNameAndParamTypes("parentStatic"));
    }

    /**
     * DF-002：未覆写与已覆写的接口默认方法在两入口中均只保留一份声明。
     */
    @Test
    void df002InterfaceDefaultMethodDiscoveryConsistency() {
        for (Class<?> target : List.of(DefaultMethodImplEntity.class, DefaultMethodOverrideEntity.class)) {
            Set<String> expected = reflectedMethods(target);
            assertEquals(expected, discoveredMethods(target));
            assertEquals(expected, indexedMethods(target));
        }

        MethodAccessors inherited = accessors(DefaultMethodImplEntity.class);
        int inheritedIndex = inherited.getMethodIndexByNameAndParamTypes("defaultMethod");
        assertTrue(inheritedIndex >= 0);
        assertEquals("default-method", inherited.invoke(inheritedIndex, new DefaultMethodImplEntity()));

        MethodAccessors overridden = accessors(DefaultMethodOverrideEntity.class);
        int overriddenIndex = overridden.getMethodIndexByNameAndParamTypes("defaultMethod");
        assertTrue(overriddenIndex >= 0);
        assertEquals("override-method", overridden.invoke(overriddenIndex, new DefaultMethodOverrideEntity()));
    }

    /**
     * DF-003：桥接与合成方法不进入两入口的方法集合，真实业务方法仍可定位调用。
     */
    @Test
    void df003BridgeMethodExclusionConsistency() {
        Class<?> target = BridgeEntity.class;
        assertTrue(candidates(target).values().stream().anyMatch(Method::isBridge),
                "夹具 K 应生成桥接方法");
        Set<String> expected = reflectedMethods(target);

        assertEquals(expected, discoveredMethods(target));
        assertEquals(expected, indexedMethods(target));
        assertFalse(expected.contains(methodKey("apply", Object.class)));

        MethodAccessors accessors = accessors(target);
        assertEquals(-1, accessors.getMethodIndexByNameAndParamTypes("apply", Object.class));
        int realIndex = accessors.getMethodIndexByNameAndParamTypes("apply", String.class);
        assertTrue(realIndex >= 0);
        assertEquals(4, accessors.invoke(realIndex, new BridgeEntity(), "abcd"));
    }

    /**
     * 反射逐层收集并去重后的基准方法集合，按成员访问范围说明过滤不入索引项。
     *
     * @param target 目标类
     * @return 「名称 + 参数类型」键集合
     */
    private static Set<String> reflectedMethods(Class<?> target) {
        Set<String> result = new LinkedHashSet<>();
        for (Method method : candidates(target).values()) {
            if (Modifier.isStatic(method.getModifiers()) || method.isSynthetic() || method.isBridge()) {
                continue;
            }
            result.add(methodKey(method));
        }
        return result;
    }

    /**
     * 成员解析入口发现的方法集合。
     *
     * @param target 目标类
     * @return 「名称 + 参数类型」键集合
     */
    private static Set<String> discoveredMethods(Class<?> target) {
        Set<String> result = new LinkedHashSet<>();
        for (MethodAccessMeta access : ByteBeanMemberResolver.resolveMethods(target)) {
            result.add(methodKey(access.method()));
        }
        return result;
    }

    /**
     * 统一索引查询入口可定位的方法集合。
     *
     * @param target 目标类
     * @return 「名称 + 参数类型」键集合
     */
    private static Set<String> indexedMethods(Class<?> target) {
        MethodAccessors accessors = accessors(target);
        Set<String> result = new LinkedHashSet<>();
        for (Method method : candidates(target).values()) {
            if (accessors.getMethodIndexByMethod(method) >= 0) {
                result.add(methodKey(method));
            }
        }
        return result;
    }

    /**
     * 反射原始候选方法的去重视图，离目标最近的声明优先。
     *
     * @param target 目标类
     * @return 键到反射方法的映射
     */
    private static Map<String, Method> candidates(Class<?> target) {
        Map<String, Method> result = new LinkedHashMap<>();
        for (Class<?> current = target; current != null && current != Object.class; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                result.putIfAbsent(methodKey(method), method);
            }
        }
        for (Class<?> iface : allInterfaces(target)) {
            for (Method method : iface.getDeclaredMethods()) {
                if (method.isDefault()) {
                    result.putIfAbsent(methodKey(method), method);
                }
            }
        }
        return result;
    }

    /**
     * 收集目标类及其继承链实现的所有接口。
     *
     * @param target 目标类
     * @return 接口集合
     */
    private static Set<Class<?>> allInterfaces(Class<?> target) {
        Set<Class<?>> result = new LinkedHashSet<>();
        for (Class<?> current = target; current != null && current != Object.class; current = current.getSuperclass()) {
            collectInterfaces(current, result);
        }
        return result;
    }

    /**
     * 递归收集接口及其父接口。
     *
     * @param type   当前接口或类
     * @param result 接口集合
     */
    private static void collectInterfaces(Class<?> type, Set<Class<?>> result) {
        for (Class<?> iface : type.getInterfaces()) {
            if (result.add(iface)) {
                collectInterfaces(iface, result);
            }
        }
    }

    /**
     * 生成不依赖声明类的方法身份键。
     *
     * @param method 反射方法
     * @return 身份键
     */
    private static String methodKey(Method method) {
        return methodKey(method.getName(), method.getParameterTypes());
    }

    /**
     * 生成不依赖声明类的方法身份键。
     *
     * @param name       方法名
     * @param paramTypes 参数类型列表
     * @return 身份键
     */
    private static String methodKey(String name, Class<?>... paramTypes) {
        return name + Arrays.toString(paramTypes);
    }

    /**
     * 获取目标类的统一索引入口。
     *
     * @param target 目标类
     * @return 非空入口
     */
    private static MethodAccessors accessors(Class<?> target) {
        Holder<MethodAccessors> holder = MethodAccessors.of(target);
        assertTrue(holder.nonEmpty(), "目标类应可定位方法: " + target.getName());
        return holder.value();
    }
}
