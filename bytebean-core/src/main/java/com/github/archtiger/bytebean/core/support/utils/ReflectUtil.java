package com.github.archtiger.bytebean.core.support.utils;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.Function;

/**
 * 反射工具类。
 * <p>
 * 设计约定：
 * <ul>
 *   <li>字段、方法、构造器各自只缓存一份“原始反射视图”，不为不同可见性或继承组合重复建缓存；</li>
 *   <li>对外方法从原始视图按自身行为语义过滤返回，过滤结果不缓存；</li>
 *   <li>所有返回的列表都是不可变列表，避免调用方修改缓存内容；</li>
 *   <li>缓存 key/value 均使用弱引用，目标类可被 JVM 卸载时缓存随之回收。</li>
 * </ul>
 * <p>
 * 三类原始视图的定义：
 * <ul>
 *   <li>{@link #getFields(Class)}：目标类及父类链声明的全部字段，子类字段在前；</li>
 *   <li>{@link #getMethods(Class)}：目标类、父类链声明的方法、接口默认方法和 Object 方法；</li>
 *   <li>{@link #getConstructors(Class)}：目标类自身声明的全部构造器，包括 private。</li>
 * </ul>
 * 本工具类只提供反射数据的收集、过滤与缓存，不决定这些成员是否可被业务使用。
 *
 * @author archtiger
 */
public final class ReflectUtil {

    /**
     * 字段原始视图缓存。
     * <p>
     * 值由 {@link #collectFields(Class)} 生成：沿父类链收集所有 {@code getDeclaredFields()}，
     * 子类字段在前、父类字段在后。包含 private/static/transient/synthetic 字段，
     * 同名父子类字段同时保留，不做去重。
     */
    private static final LoadingCache<Class<?>, List<Field>> FIELDS_CACHE =
            newCache(ReflectUtil::collectFields);

    /**
     * 方法原始视图缓存。
     * <p>
     * 值由 {@link #collectMethods(Class)} 生成：收集目标类及父类链声明的方法、
     * 各级类实现的接口默认方法，最终按 {@link #methodUniqueKey(Method)} 去重。
     * 包含 private/static/bridge 方法，也包含 Object 方法。
     * 对于接口类型直接使用 {@code Class#getMethods()} 获取其公开方法视图。
     */
    private static final LoadingCache<Class<?>, List<Method>> METHODS_CACHE =
            newCache(ReflectUtil::collectMethods);

    /**
     * 构造器原始视图缓存。
     * <p>
     * 值由 {@link #collectConstructors(Class)} 生成：仅目标类自身声明的全部构造器，包含 private。
     * 构造器不继承，因此不涉及父类链。
     */
    private static final LoadingCache<Class<?>, List<Constructor<?>>> CONSTRUCTORS_CACHE =
            newCache(ReflectUtil::collectConstructors);

    private ReflectUtil() {
    }

    /**
     * 返回目标类自身声明的字段。
     * <p>
     * 行为：从 {@link #getFields(Class)} 的原始视图中过滤出
     * {@code field.getDeclaringClass() == beanClass} 的字段。
     * <ul>
     *   <li>只包含目标类自身声明字段，不包含父类字段；</li>
     *   <li>包含 private、protected、包私有、public 字段；</li>
     *   <li>包含 static、transient、synthetic 字段；</li>
     *   <li>返回的是新生成的不可变列表，过滤结果不缓存。</li>
     * </ul>
     *
     * @param beanClass 目标类，非 null
     * @return 不可变字段列表；无声明字段时为空列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Field> getDeclaredFields(Class<?> beanClass) {
        return getFieldsDirectly(beanClass, false);
    }

    /**
     * 返回目标类及父类链的全部字段。
     * <p>
     * 行为：从目标类开始沿 {@code getSuperclass()} 向上收集各级 {@code getDeclaredFields()}。
     * <ul>
     *   <li>子类字段在前，父类字段在后；</li>
     *   <li>包含 private、protected、包私有、public 字段；</li>
     *   <li>包含 static、transient、synthetic 字段；</li>
     *   <li>父子类同名字段同时保留，不做去重；</li>
     *   <li>返回缓存中的原始不可变视图，调用方不可修改。</li>
     * </ul>
     *
     * @param beanClass 目标类，非 null
     * @return 不可变字段列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Field> getFields(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        return FIELDS_CACHE.get(beanClass);
    }

    /**
     * 按是否包含父类字段过滤字段原始视图。
     * <p>
     * 行为：
     * <ul>
     *   <li>{@code withSuperClassFields=true}：直接返回 {@link #getFields(Class)} 的原始视图；</li>
     *   <li>{@code withSuperClassFields=false}：只保留声明类等于 beanClass 的字段；</li>
     *   <li>过滤结果不缓存；</li>
     *   <li>返回的列表不可修改。</li>
     * </ul>
     *
     * @param beanClass            目标类，非 null
     * @param withSuperClassFields 是否包含父类字段
     * @return 不可变字段列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Field> getFieldsDirectly(Class<?> beanClass, boolean withSuperClassFields) {
        List<Field> fields = getFields(beanClass);
        if (withSuperClassFields) {
            return fields;
        }
        return fields.stream()
                .filter(field -> field.getDeclaringClass() == beanClass)
                .toList();
    }

    /**
     * 返回目标类自身声明的方法。
     * <p>
     * 行为：从 {@link #getMethods(Class)} 的原始视图中过滤出
     * {@code method.getDeclaringClass() == beanClass} 的方法。
     * <ul>
     *   <li>只包含目标类自身声明方法，不包含父类方法；</li>
     *   <li>不包含 Object 方法和接口默认方法；</li>
     *   <li>包含 private、protected、包私有、public 方法；</li>
     *   <li>包含 static 和 bridge 方法；</li>
     *   <li>返回的是新生成的不可变列表，过滤结果不缓存。</li>
     * </ul>
     *
     * @param beanClass 目标类，非 null
     * @return 不可变方法列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Method> getDeclaredMethods(Class<?> beanClass) {
        return getMethodsDirectly(beanClass, false, false);
    }

    /**
     * 返回方法原始视图。
     * <p>
     * 行为：
     * <ul>
     *   <li>普通类：收集目标类及父类链声明的方法、各级类实现的接口默认方法和 Object 方法；</li>
     *   <li>接口类型：直接返回 {@code beanClass.getMethods()} 的结果；</li>
     *   <li>包含 private、protected、包私有、public 方法，以及 static 和 bridge 方法；</li>
     *   <li>按 {@link #methodUniqueKey(Method)} 去重，保留首次出现的方法，即子类声明优先；</li>
     *   <li>返回缓存中的原始不可变视图，调用方不可修改。</li>
     * </ul>
     *
     * @param beanClass 目标类，非 null
     * @return 不可变方法列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Method> getMethods(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        return METHODS_CACHE.get(beanClass);
    }

    /**
     * 按继承与 Object 开关过滤方法原始视图。
     * <p>
     * 行为：
     * <ul>
     *   <li>总是保留 beanClass 自身声明的方法；</li>
     *   <li>{@code withSupers=false}：只保留 beanClass 自身声明的方法；</li>
     *   <li>{@code withSupers=true}：额外保留父类链方法，以及 beanClass 可 assignable 的接口方法；</li>
     *   <li>{@code withMethodFromObject=false}：移除 Object 声明的方法；</li>
     *   <li>过滤结果不缓存，返回的列表不可修改。</li>
     * </ul>
     *
     * @param beanClass            目标类，非 null
     * @param withSupers           是否包含父类或接口方法
     * @param withMethodFromObject 是否包含 Object 方法
     * @return 不可变方法列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Method> getMethodsDirectly(Class<?> beanClass,
                                                  boolean withSupers,
                                                  boolean withMethodFromObject) {
        List<Method> methods = getMethods(beanClass);
        return methods.stream()
                .filter(method -> withMethodFromObject || method.getDeclaringClass() != Object.class)
                .filter(method -> {
                    Class<?> declaringClass = method.getDeclaringClass();
                    if (declaringClass == beanClass) {
                        return true;
                    }
                    if (!withSupers) {
                        return false;
                    }
                    return isInSuperChain(declaringClass, beanClass)
                            || (declaringClass.isInterface() && declaringClass.isAssignableFrom(beanClass));
                })
                .toList();
    }

    /**
     * 返回目标类自身声明的全部构造器。
     * <p>
     * 行为：返回 {@code beanClass.getDeclaredConstructors()} 的缓存视图。
     * <ul>
     *   <li>包含 public、protected、包私有和 private 构造器；</li>
     *   <li>构造器不继承，因此不包含父类构造器；</li>
     *   <li>返回缓存中的原始不可变列表，调用方不可修改。</li>
     * </ul>
     *
     * @param beanClass 目标类，非 null
     * @return 不可变构造器列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Constructor<?>> getConstructors(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        return CONSTRUCTORS_CACHE.get(beanClass);
    }

    /**
     * 返回目标类自身声明的全部构造器。
     * <p>
     * 行为与 {@link #getConstructors(Class)} 完全一致，复用同一份缓存。
     * 该别名用于表达“构造器本身只有声明视图，没有继承视图”。
     *
     * @param beanClass 目标类，非 null
     * @return 不可变构造器列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Constructor<?>> getDeclaredConstructors(Class<?> beanClass) {
        return getConstructors(beanClass);
    }

    /**
     * 直接反射获取目标类自身声明的全部构造器，不读缓存。
     * <p>
     * 行为：调用 {@code beanClass.getDeclaredConstructors()} 并转换为不可变列表。
     * <ul>
     *   <li>包含 private 构造器；</li>
     *   <li>每次调用都会重新反射，不与 {@link #getConstructors(Class)} 共享列表实例；</li>
     *   <li>返回的列表不可修改。</li>
     * </ul>
     *
     * @param beanClass 目标类，非 null
     * @return 不可变构造器列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Constructor<?>> getConstructorsDirectly(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        return toList(beanClass.getDeclaredConstructors());
    }

    /**
     * 收集字段原始视图。
     * <p>
     * 从目标类开始沿 {@code getSuperclass()} 向上遍历，逐个追加 {@code getDeclaredFields()}。
     * 子类在前、父类在后；不做字段去重、不做可见性过滤。
     *
     * @param beanClass 目标类
     * @return 不可变字段列表
     */
    private static List<Field> collectFields(Class<?> beanClass) {
        List<Field> fields = new ArrayList<>();
        Class<?> searchType = beanClass;
        while (searchType != null) {
            Collections.addAll(fields, searchType.getDeclaredFields());
            searchType = searchType.getSuperclass();
        }
        return List.copyOf(fields);
    }

    /**
     * 收集方法原始视图。
     * <p>
     * 对于接口，直接返回 {@code beanClass.getMethods()}。
     * 对于普通类，沿父类链遍历：先加入当前类 {@code getDeclaredMethods()}，再加入当前类
     * 直接实现接口中的非抽象方法（默认方法），并按 {@link #methodUniqueKey(Method)} 保留首次出现的方法。
     *
     * @param beanClass 目标类
     * @return 不可变方法列表
     */
    private static List<Method> collectMethods(Class<?> beanClass) {
        if (beanClass.isInterface()) {
            return toList(beanClass.getMethods());
        }

        Map<String, Method> result = new LinkedHashMap<>();
        Class<?> searchType = beanClass;
        while (searchType != null) {
            for (Method method : searchType.getDeclaredMethods()) {
                result.putIfAbsent(methodUniqueKey(method), method);
            }
            for (Method method : getDefaultMethodsFromInterface(searchType)) {
                result.putIfAbsent(methodUniqueKey(method), method);
            }
            searchType = searchType.getSuperclass();
        }
        return List.copyOf(result.values());
    }

    /**
     * 收集构造器原始视图。
     *
     * @param beanClass 目标类
     * @return 不可变构造器列表
     */
    private static List<Constructor<?>> collectConstructors(Class<?> beanClass) {
        return toList(beanClass.getDeclaredConstructors());
    }

    /**
     * 收集指定类直接实现接口中的非抽象方法。
     * <p>
     * 通过接口的 {@code getMethods()} 获取 public 方法后过滤掉 abstract 方法，
     * 只保留接口默认方法。
     *
     * @param beanClass 目标类
     * @return 接口默认方法列表
     */
    private static List<Method> getDefaultMethodsFromInterface(Class<?> beanClass) {
        List<Method> result = new ArrayList<>();
        for (Class<?> interfaceClass : beanClass.getInterfaces()) {
            for (Method method : interfaceClass.getMethods()) {
                if (!Modifier.isAbstract(method.getModifiers())) {
                    result.add(method);
                }
            }
        }
        return result;
    }

    /**
     * 判断 declaringClass 是否位于 beanClass 的父类链上。
     *
     * @param declaringClass 方法/字段声明类
     * @param beanClass      目标类
     * @return true 表示 declaringClass 是 beanClass 或其父类
     */
    private static boolean isInSuperChain(Class<?> declaringClass, Class<?> beanClass) {
        for (Class<?> current = beanClass; current != null; current = current.getSuperclass()) {
            if (current == declaringClass) {
                return true;
            }
        }
        return false;
    }

    /**
     * 生成方法唯一键。
     * <p>
     * 格式为：{@code 返回类型全限定名#方法名:参数类型1,参数类型2...}。
     * 无参方法不带冒号；该键用于覆写/桥接方法的去重。
     *
     * @param method 目标方法
     * @return 方法唯一键
     */
    private static String methodUniqueKey(Method method) {
        StringBuilder key = new StringBuilder()
                .append(method.getReturnType().getName())
                .append('#')
                .append(method.getName());
        Class<?>[] parameterTypes = method.getParameterTypes();
        for (int i = 0; i < parameterTypes.length; i++) {
            key.append(i == 0 ? ':' : ',').append(parameterTypes[i].getName());
        }
        return key.toString();
    }

    /**
     * 创建弱引用 LoadingCache。
     * <p>
     * key/value 都使用弱引用，避免缓存阻止目标 Class 被卸载；
     * loader 只在缓存未命中时执行。
     *
     * @param loader 缓存加载器
     * @param <T>    缓存值元素类型
     * @return LoadingCache
     */
    private static <T> LoadingCache<Class<?>, List<T>> newCache(Function<Class<?>, List<T>> loader) {
        return Caffeine.newBuilder()
                .weakKeys()
                .weakValues()
                .build(loader::apply);
    }

    /**
     * 将反射数组转换为不可变列表。
     *
     * @param values 反射数组
     * @param <T>    元素类型
     * @return 不可变列表
     */
    private static <T> List<T> toList(T[] values) {
        return List.copyOf(Arrays.asList(values));
    }
}
