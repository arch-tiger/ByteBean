package com.github.archtiger.bytebean.core.support.model;

import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import net.bytebuddy.jar.asm.Type;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 方法分组，按参数数量分组，保证参数0-5的特化表全局索引连续
 *
 * @param ok 是否成功
 * @param methodAllList 所有方法列表
 * @param method0List 无参方法列表
 * @param method1List 单参方法列表
 * @param method2List 双参方法列表
 * @param method3List 三参方法列表
 * @param method4List 四参方法列表
 * @param method5List 五参方法列表
 * @author ZIJIDELU
 */
public record MethodGroup(
        boolean ok,
        List<MethodIdentify> methodAllList,
        List<MethodIdentify> method0List,
        List<MethodIdentify> method1List,
        List<MethodIdentify> method2List,
        List<MethodIdentify> method3List,
        List<MethodIdentify> method4List,
        List<MethodIdentify> method5List
) {
    private static final ClassValue<MethodGroup> CACHE = new SimpleClassValue<>(MethodGroup::doCreate);
    private static final MethodGroup FAIL_METHOD_GROUP = new MethodGroup(
            false,
            Collections.emptyList(),
            Collections.emptyList(),
            Collections.emptyList(),
            Collections.emptyList(),
            Collections.emptyList(),
            Collections.emptyList(),
            Collections.emptyList()
    );

    private static MethodGroup doCreate(Class<?> targetClass) {
        List<MethodAccess> methods = ByteBeanMemberResolver.resolveMethods(targetClass);
        if (methods.isEmpty()) {
            return FAIL_METHOD_GROUP;
        }

        // 分类：按参数数量分组
        List<MethodAccess> method0List = new ArrayList<>();
        List<MethodAccess> method1List = new ArrayList<>();
        List<MethodAccess> method2List = new ArrayList<>();
        List<MethodAccess> method3List = new ArrayList<>();
        List<MethodAccess> method4List = new ArrayList<>();
        List<MethodAccess> method5List = new ArrayList<>();
        List<MethodAccess> otherMethodList = new ArrayList<>();  // 超过5个参数的方法

        for (MethodAccess access : methods) {
            Method method = access.method();
            int paramCount = method.getParameterCount();
            if (paramCount == 0) {
                method0List.add(access);
            } else if (paramCount == 1) {
                method1List.add(access);
            } else if (paramCount == 2) {
                method2List.add(access);
            } else if (paramCount == 3) {
                method3List.add(access);
            } else if (paramCount == 4) {
                method4List.add(access);
            } else if (paramCount == 5) {
                method5List.add(access);
            } else {
                otherMethodList.add(access);
            }
        }

        // 对每个特化表内部排序：按 方法名 + 参数类型 + 参数数量
        final Comparator<MethodAccess> methodComparator = Comparator
                .comparing((MethodAccess access) -> access.method().getName())
                .thenComparing(access -> Type.getMethodDescriptor(access.method()));

        // 针对单参数方法的特殊排序：优先按参数类型排序（基本类型聚集），其次按方法名
        final Comparator<MethodAccess> method1Comparator = (a1, a2) -> {
            int typeOrder1 = getParamTypeOrder(a1.method().getParameterTypes()[0]);
            int typeOrder2 = getParamTypeOrder(a2.method().getParameterTypes()[0]);
            if (typeOrder1 != typeOrder2) {
                return Integer.compare(typeOrder1, typeOrder2);
            }
            return methodComparator.compare(a1, a2);
        };

        // 针对无参方法的特殊排序：优先按返回值类型排序（基本类型聚集），其次按方法名
        final Comparator<MethodAccess> method0Comparator = (a1, a2) -> {
            int typeOrder1 = getReturnTypeOrder(a1.method().getReturnType());
            int typeOrder2 = getReturnTypeOrder(a2.method().getReturnType());
            if (typeOrder1 != typeOrder2) {
                return Integer.compare(typeOrder1, typeOrder2);
            }
            return methodComparator.compare(a1, a2);
        };

        method0List.sort(method0Comparator); // 使用特殊的排序
        method1List.sort(method1Comparator); // 使用特殊的排序
        method2List.sort(methodComparator);
        method3List.sort(methodComparator);
        method4List.sort(methodComparator);
        method5List.sort(methodComparator);
        otherMethodList.sort(methodComparator);

        final AtomicInteger globalIndex = new AtomicInteger(0);

        List<MethodIdentify> identifyMethodAllList = new ArrayList<>();

        List<MethodIdentify> identifyMethod0List = method0List.stream()
                .map(access -> new MethodIdentify(access, globalIndex.getAndIncrement()))
                .toList();
        List<MethodIdentify> identifyMethod1List = method1List.stream()
                .map(access -> new MethodIdentify(access, globalIndex.getAndIncrement()))
                .toList();
        List<MethodIdentify> identifyMethod2List = method2List.stream()
                .map(access -> new MethodIdentify(access, globalIndex.getAndIncrement()))
                .toList();
        List<MethodIdentify> identifyMethod3List = method3List.stream()
                .map(access -> new MethodIdentify(access, globalIndex.getAndIncrement()))
                .toList();
        List<MethodIdentify> identifyMethod4List = method4List.stream()
                .map(access -> new MethodIdentify(access, globalIndex.getAndIncrement()))
                .toList();
        List<MethodIdentify> identifyMethod5List = method5List.stream()
                .map(access -> new MethodIdentify(access, globalIndex.getAndIncrement()))
                .toList();
        List<MethodIdentify> identifyOtherMethodList = otherMethodList.stream()
                .map(access -> new MethodIdentify(access, globalIndex.getAndIncrement()))
                .toList();
        // 按顺序将特化表加入总表，确保索引连续
        identifyMethodAllList.addAll(identifyMethod0List);
        identifyMethodAllList.addAll(identifyMethod1List);
        identifyMethodAllList.addAll(identifyMethod2List);
        identifyMethodAllList.addAll(identifyMethod3List);
        identifyMethodAllList.addAll(identifyMethod4List);
        identifyMethodAllList.addAll(identifyMethod5List);
        identifyMethodAllList.addAll(identifyOtherMethodList);

        return new MethodGroup(
                true,
                identifyMethodAllList,
                identifyMethod0List.isEmpty() ? Collections.emptyList() : identifyMethod0List,
                identifyMethod1List.isEmpty() ? Collections.emptyList() : identifyMethod1List,
                identifyMethod2List.isEmpty() ? Collections.emptyList() : identifyMethod2List,
                identifyMethod3List.isEmpty() ? Collections.emptyList() : identifyMethod3List,
                identifyMethod4List.isEmpty() ? Collections.emptyList() : identifyMethod4List,
                identifyMethod5List.isEmpty() ? Collections.emptyList() : identifyMethod5List
        );
    }

    private static int getParamTypeOrder(Class<?> type) {
        return getTypeOrder(type);
    }

    private static int getReturnTypeOrder(Class<?> type) {
        return getTypeOrder(type);
    }

    private static int getTypeOrder(Class<?> type) {
        if (type == int.class) return 1;
        if (type == long.class) return 2;
        if (type == float.class) return 3;
        if (type == double.class) return 4;
        if (type == boolean.class) return 5;
        if (type == byte.class) return 6;
        if (type == short.class) return 7;
        if (type == char.class) return 8;
        return 9; // Object or other types
    }

    /**
     * 创建方法分组
     *
     * @param targetClass 目标类
     * @return MethodGroup 实例
     */
    public static MethodGroup of(Class<?> targetClass) {
        return CACHE.get(targetClass);
    }
}
