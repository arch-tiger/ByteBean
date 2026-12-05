package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import com.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.core.support.model.MethodAccessMeta;
import com.github.archtiger.bytebean.core.support.model.MethodGroup;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 方法访问器集合，聚合目标类及其继承链上的全部可访问方法，
 * 维护统一索引空间并委托给对应声明类的 {@link MethodInvoker} 执行调用。
 * <p>
 * 调用方传入的是继承链统一索引，基础 invoker 只接受声明类内局部索引；
 * 本类在转发前完成「统一索引 → 声明类 + 局部索引」的转换，避免父类方法被错误路由。
 * <p>
 * 本类不可变：全部字段均为 final，且方法表在构造期一次性建成，{@link #of(Class)} 返回的实例可安全跨线程共享。
 * 因此声明为 final，禁止子类改写调用入口语义、破坏「统一索引 → 声明类内局部索引」这一路由约定。
 * <p>
 * <b>与 {@link FieldAccessors} 的实现差异（局部索引来源）：</b>
 * 方法侧不要求全局视图中同一声明类的方法连续，也不依赖「子类 → 父类」的层级排序。
 * 本类为每个声明类重建局部视图 {@code MethodGroup.of(declaringClass).filterDeclared(declaringClass)}，
 * 以 {@link Method} 对象为键显式查出局部索引；基础 invoker 的字节码与 MethodHandle 两条路径使用同一表达式建表，
 * 因此即使父类与子类方法在全局列表中按名称交错排列，两层索引也不会错位，映射缺失时快速失败。
 * 字段侧则相反：{@link FieldAccessors} 依赖 {@code resolveFields} 的层级排序保证同声明类字段连续，
 * 在声明类切换时重置游标递增得到局部索引；若把字段也改成交错排序，才会导致局部索引错配。
 * <p>
 * <b>设计规范：</b>{@code docs/规范/MethodInvoker设计规范.md}（字段侧对照见 {@code docs/规范/FieldInvoker设计规范.md}）。
 *
 * @author archtiger
 */
public final class MethodAccessors implements MethodInvoker {

    /**
     * MethodAccessors 全局缓存，按目标 Class 索引。
     * 使用 Caffeine 弱引用，在目标 Class 被卸载时自动清除缓存条目。
     */
    private static final Cache<Class<?>, MethodAccessors> METHOD_ACCESSORS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 与方法名/参数类型数组并行的基础访问器数组。
     * 下标 i 处的 MethodInvoker 负责 methodNames[i] 方法的实际调用。
     */
    private final MethodInvoker[] methodInvokers;

    /**
     * 方法名称数组，按统一索引顺序排列。
     */
    private final String[] methodNames;

    /**
     * 方法参数类型数组，按统一索引顺序排列，与 methodNames 一一对应。
     */
    private final Class<?>[][] methodParamTypes;

    /**
     * 每个统一索引对应的「声明类内局部索引」数组。
     * 基础 invoker 只认识当前声明类自己声明的方法，不能直接透传统一索引。
     */
    private final int[] localIndexes;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     *
     * @param methodInvokers   按声明类路由的基础访问器数组
     * @param methodNames      方法名称数组
     * @param methodParamTypes 方法参数类型数组
     * @param localIndexes     统一索引对应的声明类内局部索引数组
     */
    private MethodAccessors(MethodInvoker[] methodInvokers,
                            String[] methodNames,
                            Class<?>[][] methodParamTypes,
                            int[] localIndexes) {
        this.methodInvokers = methodInvokers;
        this.methodNames = methodNames;
        this.methodParamTypes = methodParamTypes;
        this.localIndexes = localIndexes;
    }

    /**
     * 为目标类创建 MethodAccessors 实例（有缓存）。
     *
     * @param targetClass 目标类，不能为 null
     * @return MethodAccessors 实例；无可用方法时返回 null
     */
    @Nullable
    public static MethodAccessors of(Class<?> targetClass) {
        return METHOD_ACCESSORS_CACHE.get(targetClass, k -> {
            final MethodGroup methodGroup = MethodGroup.of(targetClass);
            if (!methodGroup.ok()) {
                return null;
            }
            final int methodCount = methodGroup.methodAllList().size();

            // 四个数组的引用在建成后不再变更（仅按下标写元素），故声明为 final；
            // 这样 lambda 内的捕获引用也是不可变的，方法表建成后即为只读数据结构。
            final String[] methodNames = new String[methodCount];
            final Class<?>[][] methodParamTypes = new Class<?>[methodCount][];
            final MethodInvoker[] methodInvokers = new MethodInvoker[methodCount];
            final int[] localIndexes = new int[methodCount];

            // 同一声明类共享一个基础 invoker 与一份局部索引映射，避免重复生成/重复查表。
            final Map<Class<?>, MethodInvoker> invokerCache = new HashMap<>();
            final Map<Class<?>, Map<Method, Integer>> localIndexCache = new HashMap<>();

            for (int i = 0; i < methodCount; i++) {
                // 以下均为循环体内的新变量（每次迭代重新创建），各自只在声明处赋值一次，可用 final。
                final MethodAccessMeta access = methodGroup.methodAllList().get(i).access();
                final Method method = access.method();
                final Class<?> declaringClass = method.getDeclaringClass();

                // 路由到方法声明类对应的基础 invoker；该类只声明自己的方法。
                final MethodInvoker invoker = invokerCache.computeIfAbsent(declaringClass, MethodAccessors::invokerFor);
                final Map<Method, Integer> localIndexMap = localIndexCache.computeIfAbsent(
                        declaringClass, MethodAccessors::createLocalIndexMap);

                final Integer localIndex = localIndexMap.get(method);
                if (localIndex == null) {
                    // 全局视图来自同一个 resolver，理论上不可能在局部视图中找不到；
                    // 一旦发生说明两层视图不一致，必须快速失败而不是静默使用错误索引。
                    throw new IllegalStateException("Method not found in declared group: " + method);
                }

                methodNames[i] = method.getName();
                methodParamTypes[i] = method.getParameterTypes();
                methodInvokers[i] = invoker;
                localIndexes[i] = localIndex;
            }

            return new MethodAccessors(methodInvokers, methodNames, methodParamTypes, localIndexes);
        });
    }

    /**
     * 创建指定声明类的方法到局部索引映射。
     *
     * @param declaringClass 声明类
     * @return 方法反射对象到局部索引的映射
     */
    private static Map<Method, Integer> createLocalIndexMap(Class<?> declaringClass) {
        Map<Method, Integer> localIndexMap = new HashMap<>();
        // 与基础 invoker 使用相同的过滤口径：按声明类丢弃非当前类方法后再建立局部索引。
        for (MethodIdentify identify : MethodGroup.of(declaringClass).filterDeclared(declaringClass).methodAllList()) {
            localIndexMap.put(identify.access().method(), identify.index());
        }
        return localIndexMap;
    }

    /**
     * 为声明类创建基础 invoker，优先字节码路径，失败时回退 MethodHandle。
     *
     * @param declaringClass 声明类
     * @return 基础方法访问器
     */
    private static MethodInvoker invokerFor(Class<?> declaringClass) {
        MethodByteCodeInvoker byteCodeInvoker = MethodByteCodeInvoker.of(declaringClass);
        return Objects.requireNonNullElseGet(byteCodeInvoker, () -> MethodHandleInvoker.of(declaringClass));
    }

    /**
     * 校验调用方传入的继承链统一索引。
     *
     * @param index 统一索引
     * @throws IllegalArgumentException 索引越界时抛出
     */
    private void checkIndex(int index) {
        if (index < 0 || index >= methodNames.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
        }
    }

    /**
     * 按方法名与参数类型精确匹配统一索引。
     *
     * @param methodName 方法名；为 null 或未收录时不会命中
     * @param paramTypes 参数类型列表，按声明顺序精确匹配，不做类型兼容转换
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     */
    public int getMethodIndex(String methodName, Class<?>... paramTypes) {
        for (int i = 0, n = methodNames.length; i < n; i++) {
            if (methodNames[i].equals(methodName) && Arrays.equals(paramTypes, methodParamTypes[i])) {
                return i;
            }
        }
        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按反射方法对象的方法名与参数类型精确匹配统一索引。
     *
     * @param method 目标方法，不能为 null
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     */
    public int getMethodIndex(Method method) {
        for (int i = 0, n = methodNames.length; i < n; i++) {
            if (methodNames[i].equals(method.getName()) && Arrays.equals(method.getParameterTypes(), methodParamTypes[i])) {
                return i;
            }
        }
        return ExceptionCode.INVALID_INDEX;
    }

    // 以下调用入口统一执行两步：先校验统一索引，再转换为声明类内局部索引后转发。
    @Override
    public Object invoke(int index, Object instance, Object... args) {
        checkIndex(index);
        return methodInvokers[index].invoke(localIndexes[index], instance, args);
    }

    @Override
    public Object invoke(int index, Object instance) {
        checkIndex(index);
        return methodInvokers[index].invoke(localIndexes[index], instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg0) {
        checkIndex(index);
        return methodInvokers[index].invoke1(localIndexes[index], instance, arg0);
    }

    @Override
    public int intInvoke(int index, Object instance, Object... args) {
        checkIndex(index);
        return methodInvokers[index].intInvoke(localIndexes[index], instance, args);
    }

    @Override
    public long longInvoke(int index, Object instance, Object... args) {
        checkIndex(index);
        return methodInvokers[index].longInvoke(localIndexes[index], instance, args);
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... args) {
        checkIndex(index);
        return methodInvokers[index].floatInvoke(localIndexes[index], instance, args);
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... args) {
        checkIndex(index);
        return methodInvokers[index].doubleInvoke(localIndexes[index], instance, args);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... args) {
        checkIndex(index);
        return methodInvokers[index].booleanInvoke(localIndexes[index], instance, args);
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... args) {
        checkIndex(index);
        return methodInvokers[index].byteInvoke(localIndexes[index], instance, args);
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... args) {
        checkIndex(index);
        return methodInvokers[index].shortInvoke(localIndexes[index], instance, args);
    }

    @Override
    public char charInvoke(int index, Object instance, Object... args) {
        checkIndex(index);
        return methodInvokers[index].charInvoke(localIndexes[index], instance, args);
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg0) {
        checkIndex(index);
        return methodInvokers[index].invokeInt1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg0) {
        checkIndex(index);
        return methodInvokers[index].invokeLong1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg0) {
        checkIndex(index);
        return methodInvokers[index].invokeFloat1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg0) {
        checkIndex(index);
        return methodInvokers[index].invokeDouble1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg0) {
        checkIndex(index);
        return methodInvokers[index].invokeBoolean1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg0) {
        checkIndex(index);
        return methodInvokers[index].invokeByte1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg0) {
        checkIndex(index);
        return methodInvokers[index].invokeShort1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg0) {
        checkIndex(index);
        return methodInvokers[index].invokeChar1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg0, Object arg1) {
        checkIndex(index);
        return methodInvokers[index].invoke2(localIndexes[index], instance, arg0, arg1);
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg0, Object arg1, Object arg2) {
        checkIndex(index);
        return methodInvokers[index].invoke3(localIndexes[index], instance, arg0, arg1, arg2);
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg0, Object arg1, Object arg2, Object arg3) {
        checkIndex(index);
        return methodInvokers[index].invoke4(localIndexes[index], instance, arg0, arg1, arg2, arg3);
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg0, Object arg1, Object arg2, Object arg3, Object arg4) {
        checkIndex(index);
        return methodInvokers[index].invoke5(localIndexes[index], instance, arg0, arg1, arg2, arg3, arg4);
    }
}
