package io.github.archtiger.bytebean.core.internal.support.model;

import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 *   <li>索引先按声明类分组（子类在前），组内按参数个数分桶，各桶再按类型权重重排；</li>
 *   <li>0 参桶与 2 参及以上桶按返回类型排序，1 参桶先按参数类型、组内再按返回类型排序；</li>
 *   <li>由此同返回类型的方法在每个桶（1 参桶在每个参数类型子组）内连续，供返回类型特化入口以多段 tableswitch 直接分派；</li>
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
@Internal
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
     * 带排序权重的方法条目。
     * 权重在分桶时预计算，避免排序阶段反复调用反射。
     *
     * @param access       原始方法访问元数据
     * @param primaryOrder 主排序键；1 参桶为参数类型权重，其余桶为返回类型权重
     * @param returnOrder  次排序键，仅 1 参桶使用，为返回类型权重；其余桶为 0
     */
    private record MethodSortItem(MethodAccessMeta access, int primaryOrder, int returnOrder) {
    }

    private static MethodGroup doCreate(Class<?> targetClass) {
        return createGroup(ByteBeanMemberResolver.resolveMethods(targetClass));
    }

    /**
     * 全局视图缓存：单层弱键弱值，条目随 Class 卸载回收。
     */
    private static final Cache<Class<?>, MethodGroup> GROUP_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 单声明类局部视图缓存；计算式与 {@link #localOf(Class)} 的声明保持一致。
     * 值内的 Method 反向引用声明类，弱键弱值不阻止声明类卸载。
     */
    private static final Cache<Class<?>, MethodGroup> LOCAL_GROUP_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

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

    // 先按声明类分组（保持上游子类在前的顺序），组内按参数个数分桶并分配连续索引
    private static MethodGroup createGroup(List<MethodAccessMeta> methods) {
        if (methods.isEmpty()) {
            return FAIL_METHOD_GROUP;
        }

        final Map<Class<?>, List<MethodAccessMeta>> methodsByDeclaringClass = new LinkedHashMap<>();
        for (MethodAccessMeta access : methods) {
            methodsByDeclaringClass
                    .computeIfAbsent(access.method().getDeclaringClass(), key -> new ArrayList<>())
                    .add(access);
        }

        final Comparator<MethodSortItem> typeOrderComparator =
                Comparator.comparingInt(MethodSortItem::primaryOrder).thenComparingInt(MethodSortItem::returnOrder);
        final AtomicInteger globalIndex = new AtomicInteger(0);
        final List<MethodIdentify> identifyMethodAllList = new ArrayList<>(methods.size());
        final List<MethodIdentify> identifyMethod0List = new ArrayList<>();
        final List<MethodIdentify> identifyMethod1List = new ArrayList<>();
        final List<MethodIdentify> identifyMethod2List = new ArrayList<>();
        final List<MethodIdentify> identifyMethod3List = new ArrayList<>();
        final List<MethodIdentify> identifyMethod4List = new ArrayList<>();
        final List<MethodIdentify> identifyMethod5List = new ArrayList<>();
        final List<MethodIdentify> identifyOtherMethodList = new ArrayList<>();

        for (List<MethodAccessMeta> declaredMethods : methodsByDeclaringClass.values()) {
            List<MethodSortItem> method0List = new ArrayList<>();
            List<MethodSortItem> method1List = new ArrayList<>();
            List<MethodSortItem> method2List = new ArrayList<>();
            List<MethodSortItem> method3List = new ArrayList<>();
            List<MethodSortItem> method4List = new ArrayList<>();
            List<MethodSortItem> method5List = new ArrayList<>();
            List<MethodSortItem> otherMethodList = new ArrayList<>();

            for (MethodAccessMeta access : declaredMethods) {
                Method method = access.method();
                int paramCount = method.getParameterCount();
                final int returnOrder = getReturnTypeOrder(method.getReturnType());
                if (paramCount == 0) {
                    method0List.add(new MethodSortItem(access, returnOrder, 0));
                } else if (paramCount == 1) {
                    method1List.add(new MethodSortItem(access, getParamTypeOrder(method.getParameterTypes()[0]), returnOrder));
                } else if (paramCount == 2) {
                    method2List.add(new MethodSortItem(access, returnOrder, 0));
                } else if (paramCount == 3) {
                    method3List.add(new MethodSortItem(access, returnOrder, 0));
                } else if (paramCount == 4) {
                    method4List.add(new MethodSortItem(access, returnOrder, 0));
                } else if (paramCount == 5) {
                    method5List.add(new MethodSortItem(access, returnOrder, 0));
                } else {
                    otherMethodList.add(new MethodSortItem(access, returnOrder, 0));
                }
            }

            // 各桶按预计算权重排序：0 参与 2 参及以上按返回类型，1 参按参数类型再按返回类型。
            // 同返回类型的方法因此在每个桶内连续，供返回类型特化入口以多段跳转表直接分派。
            method0List.sort(typeOrderComparator);
            method1List.sort(typeOrderComparator);
            method2List.sort(typeOrderComparator);
            method3List.sort(typeOrderComparator);
            method4List.sort(typeOrderComparator);
            method5List.sort(typeOrderComparator);
            otherMethodList.sort(typeOrderComparator);

            final List<MethodIdentify> declared0List = method0List.stream()
                    .map(item -> new MethodIdentify(item.access(), globalIndex.getAndIncrement()))
                    .toList();
            final List<MethodIdentify> declared1List = method1List.stream()
                    .map(item -> new MethodIdentify(item.access(), globalIndex.getAndIncrement()))
                    .toList();
            final List<MethodIdentify> declared2List = method2List.stream()
                    .map(item -> new MethodIdentify(item.access(), globalIndex.getAndIncrement()))
                    .toList();
            final List<MethodIdentify> declared3List = method3List.stream()
                    .map(item -> new MethodIdentify(item.access(), globalIndex.getAndIncrement()))
                    .toList();
            final List<MethodIdentify> declared4List = method4List.stream()
                    .map(item -> new MethodIdentify(item.access(), globalIndex.getAndIncrement()))
                    .toList();
            final List<MethodIdentify> declared5List = method5List.stream()
                    .map(item -> new MethodIdentify(item.access(), globalIndex.getAndIncrement()))
                    .toList();
            final List<MethodIdentify> declaredOtherList = otherMethodList.stream()
                    .map(item -> new MethodIdentify(item.access(), globalIndex.getAndIncrement()))
                    .toList();

            // 组内按桶顺序写入总表，使同一声明类的方法在全局索引中连续
            identifyMethodAllList.addAll(declared0List);
            identifyMethodAllList.addAll(declared1List);
            identifyMethodAllList.addAll(declared2List);
            identifyMethodAllList.addAll(declared3List);
            identifyMethodAllList.addAll(declared4List);
            identifyMethodAllList.addAll(declared5List);
            identifyMethodAllList.addAll(declaredOtherList);

            identifyMethod0List.addAll(declared0List);
            identifyMethod1List.addAll(declared1List);
            identifyMethod2List.addAll(declared2List);
            identifyMethod3List.addAll(declared3List);
            identifyMethod4List.addAll(declared4List);
            identifyMethod5List.addAll(declared5List);
            identifyOtherMethodList.addAll(declaredOtherList);
        }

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
     * <p>
     * 结果按目标类弱引用缓存，不承诺同一 Class 复用同一实例；条目被回收后按同源规则重建，
     * 索引空间由确定性排序保证不变。分组内容只读，调用方不得修改返回的列表。
     *
     * @param targetClass 目标类，非 {@code null}
     * @return 目标类的方法分组；无可访问方法时返回 {@code ok=false} 的结果
     */
    public static MethodGroup of(Class<?> targetClass) {
        return GROUP_CACHE.get(targetClass, MethodGroup::doCreate);
    }

    /**
     * 返回指定声明类自身声明方法的分组视图（局部索引空间）。
     * <p>
     * 等价于 {@code of(declaringClass).filterDeclared(declaringClass)}，按声明类弱引用缓存。
     * 聚合层的局部索引映射与基础 invoker 的建表必须使用同一入口，保证局部索引同源。
     *
     * @param declaringClass 声明类，非 {@code null}
     * @return 局部方法分组；该类无可访问方法时返回 {@code ok=false} 的结果
     */
    public static MethodGroup localOf(Class<?> declaringClass) {
        return LOCAL_GROUP_CACHE.get(declaringClass, type -> of(type).filterDeclared(type));
    }

    /**
     * 返回指定声明类自身声明、且在当前访问能力下可调用方法的局部视图。
     * <p>
     * 过滤谓词为 {@link AccessCapability#isUsable(Method)}，顺序沿用 {@link #localOf(Class)} 的局部索引序，
     * 再按同一分桶规则重新分配 0 起连续索引。聚合层的局部索引映射与 public 模式字节码生成器
     * 必须共用本入口，保证两者索引空间同源。
     *
     * @param declaringClass 声明类，非 {@code null}
     * @return 可用方法分组；无可调用方法时返回 {@code ok=false} 的结果
     */
    public static MethodGroup usableLocalOf(Class<?> declaringClass) {
        return createGroup(localOf(declaringClass).methodAllList().stream()
                .map(MethodIdentify::access)
                .filter(access -> AccessCapability.isUsable(access.method()))
                .toList());
    }
}
