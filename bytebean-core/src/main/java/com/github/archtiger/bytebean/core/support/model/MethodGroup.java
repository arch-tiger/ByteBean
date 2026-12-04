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
 * 目标类的方法分组模型：把可访问方法按参数数量拆分，并为每个方法分配一个稳定的全局索引。
 * <p>
 * 本类是方法索引空间的唯一来源。字节码生成器根据这里的列表顺序生成 {@code tableswitch} 分支，
 * {@link com.github.archtiger.bytebean.core.MethodInvokerFactory} 根据这里的索引建立方法查找表，
 * 因此列表顺序和 {@link MethodIdentify#index()} 一旦确定，就不能在不同消费方之间发生变化。
 * <p>
 * 分组约定：
 * <ul>
 *   <li>{@code method0List} 到 {@code method5List} 分别保存 0~5 个参数的方法，供特化 invoke 方法使用；</li>
 *   <li>{@code methodAllList} 保存全部可访问方法，包括参数数量大于 5 的方法；</li>
 *   <li>参数数量大于 5 的方法只进入总表，不进入特化表，但仍参与全局索引分配；</li>
 *   <li>{@code methodAllList} 按索引递增顺序排列，即位置 i 上元素的索引恒为 i。</li>
 * </ul>
 * <p>
 * 使用约定：调用方应先检查 {@link #ok()}，只有成功分组时列表才有业务意义；
 * 返回列表应作为只读数据使用，不应修改其内容，否则会破坏缓存实例的共享一致性。
 *
 * @param ok             分组是否成功；目标类没有可访问方法时为 {@code false}
 * @param methodAllList  全部可访问方法，按全局索引递增排列；失败时为空列表
 * @param method0List    无参方法列表；失败时为空列表
 * @param method1List    单参方法列表；失败时为空列表
 * @param method2List    双参方法列表；失败时为空列表
 * @param method3List    三参方法列表；失败时为空列表
 * @param method4List    四参方法列表；失败时为空列表
 * @param method5List    五参方法列表；失败时为空列表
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
    /**
     * 按目标类缓存方法分组结果。
     * <p>
     * {@link ClassValue} 保证同一 {@link Class} 最终只绑定一个缓存值，计算过程线程安全；
     * 并发首次访问时底层可能重复计算，但只有一个结果会被安装，后续读取直接命中缓存。
     * 缓存项随目标类生命周期存在，目标类可卸载时缓存项可被回收，避免静态 Map 造成类加载器泄漏。
     * 这里缓存的是经过过滤、分组、排序并分配索引后的完整模型，而不是原始反射方法列表。
     */
    private static final ClassValue<MethodGroup> CACHE = new SimpleClassValue<>(MethodGroup::doCreate);

    /**
     * 分组失败的共享哨兵对象。
     * <p>
     * 当目标类没有可访问方法时返回该实例，避免为大量空类重复创建相同对象。
     * 该实例不持有目标类信息，因此可以被所有失败场景共享；其所有列表均为空，
     * 调用方必须先读取 {@link #ok()} 判断结果是否有效。
     */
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
     * 为指定目标类创建方法分组，由 {@link #CACHE} 在缓存未命中时调用。
     * <p>
     * 处理流程：
     * <ol>
     *   <li>解析目标类的可访问方法；没有可访问方法时直接返回失败哨兵；</li>
     *   <li>按参数数量把方法分入 0~5 参特化表和“其他参数数量”表；</li>
     *   <li>对每个桶内部排序，确定稳定的方法顺序；</li>
     *   <li>按固定顺序遍历各桶，从 0 开始连续分配全局索引；</li>
     *   <li>按相同的顺序拼接总表，并构造 {@link MethodGroup}。</li>
     * </ol>
     * <p>
     * 索引分配顺序是“0 参、1 参、2 参、3 参、4 参、5 参、其他参数数量”，
     * 总表顺序必须与此一致，否则特化表索引与总表索引会产生歧义。
     *
     * @param targetClass 目标类，非 {@code null}；由 {@link ClassValue#get(Class)} 保证非空
     * @return 成功时返回带完整索引的分组模型；目标类无可访问方法时返回 {@link #FAIL_METHOD_GROUP}
     */
    private static MethodGroup doCreate(Class<?> targetClass) {
        // 这里的 resolveMethods 已经应用 ByteBean 的访问规则：只保留可调用实例方法并排除 Object 方法，
        // 因此当前方法无需再次判断可见性或 invokable 状态。
        List<MethodAccess> methods = ByteBeanMemberResolver.resolveMethods(targetClass);
        // 没有可访问方法时，后续分组、索引和字节码生成都没有意义，直接返回共享失败结果。
        if (methods.isEmpty()) {
            return FAIL_METHOD_GROUP;
        }

        // 按参数数量分桶：0~5 参方法进入对应特化表，超过 5 参的方法进入 otherMethodList。
        // if/else 链保证每个方法只会进入一个桶，避免同一方法被重复分配索引。
        List<MethodAccess> method0List = new ArrayList<>();
        List<MethodAccess> method1List = new ArrayList<>();
        List<MethodAccess> method2List = new ArrayList<>();
        List<MethodAccess> method3List = new ArrayList<>();
        List<MethodAccess> method4List = new ArrayList<>();
        List<MethodAccess> method5List = new ArrayList<>();
        // 超过 5 个参数的方法：不参与特化调用，但仍需进入总表并占用全局索引。
        List<MethodAccess> otherMethodList = new ArrayList<>();

        for (MethodAccess access : methods) {
            // MethodIdentify.method() 最终返回的反射方法，这里读取其参数数量作为分桶依据。
            Method method = access.method();
            int paramCount = method.getParameterCount();
            // 参数数量已在同一个方法上确定，因此以下分支互斥，且一定命中其中一个分支。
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

        // 通用比较器：先按方法名，再按 JVM 方法描述符。
        // 描述符包含参数类型和返回值类型，可稳定区分同名重载；参数数量已经由外层分桶确定。
        // 排序结果决定后续索引分配顺序，因此比较逻辑必须保持确定性。
        final Comparator<MethodAccess> methodComparator = Comparator
                .comparing((MethodAccess access) -> access.method().getName())
                .thenComparing(access -> Type.getMethodDescriptor(access.method()));

        // 单参方法特化排序：优先让基本类型参数聚集，同类型权重内再使用通用比较器。
        // 该比较器只用于 method1List，因此 getParameterTypes()[0] 一定存在，不会越界。
        final Comparator<MethodAccess> method1Comparator = (a1, a2) -> {
            int typeOrder1 = getParamTypeOrder(a1.method().getParameterTypes()[0]);
            int typeOrder2 = getParamTypeOrder(a2.method().getParameterTypes()[0]);
            // 类型权重不同时直接按权重排序，保证基本类型方法排在引用类型方法之前。
            if (typeOrder1 != typeOrder2) {
                return Integer.compare(typeOrder1, typeOrder2);
            }
            // 权重相同时按通用规则排序，保证同一权重内部的顺序稳定。
            return methodComparator.compare(a1, a2);
        };

        // 无参方法特化排序：优先让基本类型返回值聚集，同类型权重内再使用通用比较器。
        // 无参方法没有参数可比，因此用返回值类型组织特化表，便于字节码侧按返回类型分组处理。
        final Comparator<MethodAccess> method0Comparator = (a1, a2) -> {
            int typeOrder1 = getReturnTypeOrder(a1.method().getReturnType());
            int typeOrder2 = getReturnTypeOrder(a2.method().getReturnType());
            // 类型权重不同时直接按权重排序，保证返回基本类型的方法排在引用类型方法之前。
            if (typeOrder1 != typeOrder2) {
                return Integer.compare(typeOrder1, typeOrder2);
            }
            // 权重相同时按通用规则排序，保证同一权重内部的顺序稳定。
            return methodComparator.compare(a1, a2);
        };

        // 排序完成后，各列表顺序即索引分配顺序。
        // 0 参和 1 参使用特化比较器；其余桶使用通用比较器。
        method0List.sort(method0Comparator);
        method1List.sort(method1Comparator);
        method2List.sort(methodComparator);
        method3List.sort(methodComparator);
        method4List.sort(methodComparator);
        method5List.sort(methodComparator);
        otherMethodList.sort(methodComparator);

        // 用 AtomicInteger 作为 stream lambda 外的可变索引游标：
        // Java lambda 只能捕获 final 或事实上不可变的局部变量，因此不能直接捕获 int 计数器；
        // 这里各 stream 默认顺序执行，getAndIncrement 只是按固定顺序分配 0 到 N-1 的索引。
        final AtomicInteger globalIndex = new AtomicInteger(0);

        // 总表容器：最后按与索引分配完全相同的顺序填充。
        List<MethodIdentify> identifyMethodAllList = new ArrayList<>();

        // 以下每个 stream 都按桶内已排序顺序处理，把 MethodAccess 包装成带全局索引的 MethodIdentify。
        // 桶之间按 0 参 -> 5 参 -> 其他参数数量的顺序依次消耗索引，保证索引不重复、不跳号。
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

        // 按索引分配顺序拼接总表，使 identifyMethodAllList.get(i).index() 恒等于 i。
        // 超过 5 参的方法虽然不进入特化表，但必须包含在总表中，否则总表索引会出现空洞。
        identifyMethodAllList.addAll(identifyMethod0List);
        identifyMethodAllList.addAll(identifyMethod1List);
        identifyMethodAllList.addAll(identifyMethod2List);
        identifyMethodAllList.addAll(identifyMethod3List);
        identifyMethodAllList.addAll(identifyMethod4List);
        identifyMethodAllList.addAll(identifyMethod5List);
        identifyMethodAllList.addAll(identifyOtherMethodList);

        // 空特化表统一替换为共享的 emptyList，减少无意义对象分配并明确“无此方法类别”的语义。
        // 进入此处说明 methods 非空，因此 methodAllList 一定非空；只有特化表可能为空。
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

    /**
     * 获取单参数方法排序时使用的参数类型权重。
     *
     * @param type 方法的唯一参数类型，非 {@code null}
     * @return 类型权重，数值越小排序越靠前；所有类型共用 {@link #getTypeOrder(Class)} 的规则
     */
    private static int getParamTypeOrder(Class<?> type) {
        return getTypeOrder(type);
    }

    /**
     * 获取无参方法排序时使用的返回值类型权重。
     *
     * @param type 方法返回值类型，可能为 {@code void.class}；非 {@code null}
     * @return 类型权重，数值越小排序越靠前；所有类型共用 {@link #getTypeOrder(Class)} 的规则
     */
    private static int getReturnTypeOrder(Class<?> type) {
        return getTypeOrder(type);
    }

    /**
     * 计算类型排序权重，用于把基本类型聚集在引用类型之前。
     * <p>
     * 权重不是业务优先级，而是为了让特化表的分支顺序稳定、可预测：
     * {@code int} 到 {@code char} 依次占用 1~8，其他所有类型（包括包装类、数组和自定义对象）
     * 统一占用 9。返回值类型为 {@code void.class} 时也落入默认值 9。
     *
     * @param type 待计算权重的类型，非 {@code null}
     * @return 1~9 的权重值，数值越小排序越靠前
     */
    private static int getTypeOrder(Class<?> type) {
        // 基本类型按固定顺序排列，保证同类方法的相对顺序不受反射返回顺序影响。
        if (type == int.class) return 1;
        if (type == long.class) return 2;
        if (type == float.class) return 3;
        if (type == double.class) return 4;
        if (type == boolean.class) return 5;
        if (type == byte.class) return 6;
        if (type == short.class) return 7;
        if (type == char.class) return 8;
        // 引用类型、void 以及其他未显式列出的类型统一排在基本类型之后。
        return 9;
    }

    /**
     * 返回目标类的方法分组结果。
     * <p>
     * 同一个目标类只会计算一次分组并返回同一个 {@link MethodGroup} 实例。
     * 缓存与 {@link Class} 生命周期绑定，目标类被卸载时对应缓存项可被 JVM 回收。
     * 调用方应先通过 {@link #ok()} 判断结果是否有效，再读取各方法列表。
     *
     * @param targetClass 目标类，非 {@code null}
     * @return 目标类的方法分组；目标类无可访问方法时返回 {@code ok=false} 的结果
     * @throws NullPointerException {@code targetClass} 为 {@code null} 时，由 {@link ClassValue#get(Class)} 抛出
     */
    public static MethodGroup of(Class<?> targetClass) {
        return CACHE.get(targetClass);
    }
}
