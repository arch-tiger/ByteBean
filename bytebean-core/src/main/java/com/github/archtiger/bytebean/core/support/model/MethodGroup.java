package com.github.archtiger.bytebean.core.support.model;

import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 方法分组模型：把可访问方法按参数数量拆分，并为每个方法分配稳定的连续索引。
 * <p>
 * {@link #of(Class)} 返回目标类继承链的全局视图，供 {@link MethodAccessors} 建表；
 * 基础 invoker 调用 {@link #filterDeclared(Class)} 过滤出单声明类自身方法的局部视图。
 * 两种视图的列表顺序和 {@link MethodIdentify#index()} 必须在所有消费方之间保持一致。
 * <p>
 * 分组约定：
 * <ul>
 *   <li>{@code method0List} ~ {@code method5List} 分别保存 0~5 个参数的方法，供特化 invoke 使用；</li>
 *   <li>{@code methodAllList} 保存全部可访问方法（含参数数 >5），按索引递增排列；</li>
 *   <li>调用方应先检查 {@link #ok()}，返回列表作为只读数据使用。</li>
 * </ul>
 *
 * @param ok            分组是否成功；目标类无可访问方法时为 {@code false}
 * @param methodAllList 全部可访问方法，按全局索引递增排列
 * @param method0List   无参方法列表
 * @param method1List   单参方法列表
 * @param method2List   双参方法列表
 * @param method3List   三参方法列表
 * @param method4List   四参方法列表
 * @param method5List   五参方法列表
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
    /** 分组失败的共享哨兵对象，所有列表均为空。 */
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

    /**
     * 带类型排序权重的方法条目，仅用于 0 参和 1 参桶。
     * 权重在分桶时预计算，避免排序阶段反复调用反射。
     *
     * @param access    原始方法访问元数据
     * @param typeOrder 预计算的类型排序权重，数值越小排序越靠前
     */
    private record MethodSortItem(MethodAccessMeta access, int typeOrder) {
    }

    private static MethodGroup doCreate(Class<?> targetClass) {
        return createGroup(ByteBeanMemberResolver.resolveMethods(targetClass));
    }

    /**
     * 从当前分组中过滤出指定声明类自身声明的方法，并重新分配局部索引。
     * 由基础 invoker 调用，丢弃所有非当前类方法。
     *
     * @param declaringClass 声明类，不能为 {@code null}
     * @return 只包含该类自身声明方法的分组模型；无匹配方法时返回 {@link #FAIL_METHOD_GROUP}
     */
    public MethodGroup filterDeclared(Class<?> declaringClass) {
        List<MethodAccessMeta> declaredMethods = methodAllList.stream()
                .map(MethodIdentify::access)
                .filter(access -> access.method().getDeclaringClass() == declaringClass)
                .toList();
        return createGroup(declaredMethods);
    }

    // 按给定方法列表分桶并分配连续索引
    private static MethodGroup createGroup(List<MethodAccessMeta> methods) {
        if (methods.isEmpty()) {
            return FAIL_METHOD_GROUP;
        }

        List<MethodSortItem> method0List = new ArrayList<>();
        List<MethodSortItem> method1List = new ArrayList<>();
        List<MethodAccessMeta> method2List = new ArrayList<>();
        List<MethodAccessMeta> method3List = new ArrayList<>();
        List<MethodAccessMeta> method4List = new ArrayList<>();
        List<MethodAccessMeta> method5List = new ArrayList<>();
        List<MethodAccessMeta> otherMethodList = new ArrayList<>();

        for (MethodAccessMeta access : methods) {
            Method method = access.method();
            int paramCount = method.getParameterCount();
            if (paramCount == 0) {
                method0List.add(new MethodSortItem(access, getReturnTypeOrder(method.getReturnType())));
            } else if (paramCount == 1) {
                method1List.add(new MethodSortItem(access, getParamTypeOrder(method.getParameterTypes()[0])));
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

        // 0/1 参桶按预计算类型权重重排，其余桶沿用上游顺序
        final Comparator<MethodSortItem> typeOrderComparator = Comparator.comparingInt(MethodSortItem::typeOrder);
        method0List.sort(typeOrderComparator);
        method1List.sort(typeOrderComparator);

        final AtomicInteger globalIndex = new AtomicInteger(0);
        List<MethodIdentify> identifyMethodAllList = new ArrayList<>();

        List<MethodIdentify> identifyMethod0List = method0List.stream()
                .map(item -> new MethodIdentify(item.access(), globalIndex.getAndIncrement()))
                .toList();
        List<MethodIdentify> identifyMethod1List = method1List.stream()
                .map(item -> new MethodIdentify(item.access(), globalIndex.getAndIncrement()))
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

        // 按索引分配顺序拼接总表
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

    // 计算类型排序权重，让基本类型聚集在引用类型之前
    private static int getTypeOrder(Class<?> type) {
        if (type == int.class) return 1;
        if (type == long.class) return 2;
        if (type == float.class) return 3;
        if (type == double.class) return 4;
        if (type == boolean.class) return 5;
        if (type == byte.class) return 6;
        if (type == short.class) return 7;
        if (type == char.class) return 8;
        return 9;
    }

    /**
     * 返回目标类的方法分组结果。
     * 调用方应先通过 {@link #ok()} 判断结果是否有效。
     *
     * @param targetClass 目标类，非 {@code null}
     * @return 目标类的方法分组；无可访问方法时返回 {@code ok=false} 的结果
     */
    public static MethodGroup of(Class<?> targetClass) {
        return doCreate(targetClass);
    }
}
