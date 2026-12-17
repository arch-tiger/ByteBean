package io.github.archtiger.bytebean.core.invoker.method.scenario;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.fixtures.method.BridgeEntity;
import io.github.archtiger.bytebean.core.fixtures.method.DefaultMethodHolderFixture;
import io.github.archtiger.bytebean.core.fixtures.method.DefaultMethodImplEntity;
import io.github.archtiger.bytebean.core.fixtures.method.DefaultMethodOverrideEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodGrandChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodParentEntity;
import io.github.archtiger.bytebean.core.internal.support.model.MethodAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 方法发现入口与 JDK 反射基准在继承链、接口默认方法和桥接方法上的一致性对照（DF-001 ~ DF-003）。
 */
class MethodDiscoveryConsistencyTest {

    /** DF-001：三层继承链各层实例方法均被发现，同签名只保留最靠近目标类的一份。 */
    @Test
    void df001InheritanceChainDiscoveryConsistency() throws Exception {
        Class<?> target = MethodGrandChildEntity.class;
        Set<String> expected = reflectedMethods(target);
        assertEquals(expected, discoveredMethods(target));
        assertEquals(expected, indexedMethods(target));

        MethodAccessors accessors = accessors(target);
        assertEquals("child-override-parentPublic",
                accessors.invoke(accessors.indexOfNameAndParams("parentPublic"), new MethodGrandChildEntity()));

        Method parentMethod = MethodParentEntity.class.getDeclaredMethod("parentPublic");
        assertEquals(-1, accessors.indexOfMethod(parentMethod), "父类同签名声明不入子类索引");
        int parentOwnIndex = accessors(MethodParentEntity.class).indexOfMethod(parentMethod);
        assertTrue(parentOwnIndex >= 0, "父类自身访问器应能定位其声明");
        assertEquals("child-override-parentPublic",
                accessors(MethodParentEntity.class).invoke(parentOwnIndex, new MethodGrandChildEntity()),
                "经父类访问器调用子类实例应按虚分派命中覆写实现");
        assertEquals(-1, accessors.indexOfNameAndParams("parentStatic"));
    }

    /** DF-002：接口默认方法在两入口中均存在，实体覆写后接口声明按签名去重不入索引。 */
    @Test
    void df002InterfaceDefaultMethodDiscoveryConsistency() throws Exception {
        for (Class<?> target : List.of(DefaultMethodImplEntity.class, DefaultMethodOverrideEntity.class)) {
            Set<String> expected = reflectedMethods(target);
            assertEquals(expected, discoveredMethods(target));
            assertEquals(expected, indexedMethods(target));
        }

        MethodAccessors inherited = accessors(DefaultMethodImplEntity.class);
        assertEquals("default-method", inherited.invoke(
                inherited.indexOfNameAndParams("defaultMethod"), new DefaultMethodImplEntity()));

        MethodAccessors overridden = accessors(DefaultMethodOverrideEntity.class);
        DefaultMethodOverrideEntity entity = new DefaultMethodOverrideEntity();
        assertEquals("override-method", overridden.invoke(overridden.indexOfNameAndParams("defaultMethod"), entity));

        Method interfaceMethod = DefaultMethodHolderFixture.class.getDeclaredMethod("defaultMethod");
        assertEquals(-1, overridden.indexOfMethod(interfaceMethod), "接口默认方法声明按签名去重不入索引");
        assertTrue(accessors(DefaultMethodHolderFixture.class).indexOfMethod(interfaceMethod) >= 0,
                "接口自身访问器应能定位其声明");
    }

    /** DF-003：桥接与合成方法进入两入口集合，且两种签名均可调用。 */
    @Test
    void df003BridgeMethodDiscoveryConsistency() {
        Class<?> target = BridgeEntity.class;
        assertTrue(candidates(target).stream().anyMatch(Method::isBridge), "夹具应生成桥接方法");
        Set<String> expected = reflectedMethods(target);
        assertTrue(expected.contains(methodKey(BridgeEntity.class.getName(), "apply", Object.class)));

        assertEquals(expected, discoveredMethods(target));
        assertEquals(expected, indexedMethods(target));

        MethodAccessors accessors = accessors(target);
        int bridgeIndex = accessors.indexOfNameAndParams("apply", Object.class);
        int realIndex = accessors.indexOfNameAndParams("apply", String.class);
        assertTrue(bridgeIndex >= 0 && realIndex >= 0);
        assertEquals(4, accessors.invoke(bridgeIndex, new BridgeEntity(), (Object) "abcd"));
        assertEquals(4, accessors.invoke(realIndex, new BridgeEntity(), "abcd"));
    }

    /**
     * 按 JDK 反射逐层收集、按访问规则过滤，并按签名去重后的基准方法集合。
     *
     * @param target 目标类
     * @return 「声明类 + 方法名 + 参数类型」键集合
     */
    private static Set<String> reflectedMethods(Class<?> target) {
        Set<String> result = new LinkedHashSet<>();
        Set<String> seenSignatures = new HashSet<>();
        for (Method method : candidates(target)) {
            if (Modifier.isStatic(method.getModifiers()) || isRootDeclaration(method)) {
                continue;
            }
            // 候选按子类在前排列，同签名只保留最先出现的一份
            if (seenSignatures.add(signatureKey(method))) {
                result.add(methodKey(method));
            }
        }
        return result;
    }

    /**
     * 成员解析入口发现的方法集合。
     *
     * @param target 目标类
     * @return 方法键集合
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
     * @return 方法键集合
     */
    private static Set<String> indexedMethods(Class<?> target) {
        MethodAccessors accessors = accessors(target);
        Set<String> result = new LinkedHashSet<>();
        for (Method method : candidates(target)) {
            if (accessors.indexOfMethod(method) >= 0) {
                result.add(methodKey(method));
            }
        }
        return result;
    }

    /**
     * 反射原始候选方法：目标类及父类链的声明方法，加上继承链上接口的默认方法。
     * 父子同签名按声明类区分，同一方法对象只保留首次出现。
     *
     * @param target 目标类
     * @return 反射方法集合
     */
    private static Set<Method> candidates(Class<?> target) {
        Set<Method> result = new LinkedHashSet<>();
        for (Class<?> current = target; current != null && current != Object.class; current = current.getSuperclass()) {
            result.addAll(Arrays.asList(current.getDeclaredMethods()));
            for (Class<?> iface : current.getInterfaces()) {
                for (Method method : iface.getMethods()) {
                    if (method.isDefault()) {
                        result.add(method);
                    }
                }
            }
        }
        return result;
    }

    /**
     * 判断方法是否由根类型 Object / Record 声明。
     *
     * @param method 反射方法
     * @return 根类型声明返回 true
     */
    private static boolean isRootDeclaration(Method method) {
        Class<?> declaringClass = method.getDeclaringClass();
        return declaringClass == Object.class || declaringClass == Record.class;
    }

    /**
     * 生成不含声明类的签名键：返回类型 + 方法名 + 参数类型，与索引去重口径一致。
     *
     * @param method 反射方法
     * @return 签名键
     */
    private static String signatureKey(Method method) {
        return method.getReturnType().getName() + "#" + method.getName()
                + Arrays.toString(method.getParameterTypes());
    }

    /**
     * 生成包含声明类的方法身份键。
     *
     * @param method 反射方法
     * @return 方法身份键
     */
    private static String methodKey(Method method) {
        return methodKey(method.getDeclaringClass().getName(), method.getName(), method.getParameterTypes());
    }

    /**
     * 生成包含声明类的方法身份键。
     *
     * @param name       方法名
     * @param paramTypes 参数类型列表
     * @return 方法身份键
     */
    private static String methodKey(String name, Class<?>... paramTypes) {
        return methodKey(null, name, paramTypes);
    }

    /**
     * 生成包含声明类的方法身份键。
     *
     * @param declaringClass 声明类全限定名，可为空
     * @param name           方法名
     * @param paramTypes     参数类型列表
     * @return 方法身份键
     */
    private static String methodKey(String declaringClass, String name, Class<?>... paramTypes) {
        return declaringClass + "#" + name + Arrays.toString(paramTypes);
    }

    /**
     * 获取目标类的非空聚合访问器。
     *
     * @param target 目标类
     * @return 聚合访问器
     */
    private static MethodAccessors accessors(Class<?> target) {
        Optional<MethodAccessors> holder = MethodAccessors.of(target);
        assertTrue(holder.isPresent(), "目标类应可定位方法: " + target.getName());
        return holder.orElseThrow();
    }
}
