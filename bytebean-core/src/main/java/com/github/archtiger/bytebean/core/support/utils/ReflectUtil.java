package com.github.archtiger.bytebean.core.support.utils;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * 反射工具类，行为对齐 Hutool ReflectUtil。
 * <p>
 * 设计约定：
 * <ul>
 *   <li>字段、方法、构造器各自只缓存一份“原始反射视图”，不再为不同可见性/继承组合重复建缓存；</li>
 *   <li>对外方法从原始视图按行为语义过滤返回，过滤本身不缓存；</li>
 *   <li>所有对外返回的列表都是不可变列表，避免调用方修改缓存内容；</li>
 *   <li>缓存 key/value 均使用弱引用，目标类可被 JVM 卸载时缓存随之回收。</li>
 * </ul>
 * <p>
 * 这里刻意不按 JDK {@code Class#getXxx()} 的语义实现，而是对齐 Hutool：
 * <ul>
 *   <li>{@link #getFields(Class)} 返回目标类及父类链的全部字段，子类字段在前；</li>
 *   <li>{@link #getMethods(Class)} 返回目标类、父类链、Object 方法以及接口默认方法；</li>
 *   <li>{@link #getConstructors(Class)} 返回目标类自身声明的全部构造器，包括 private。</li>
 * </ul>
 * ByteBean 自己的成员规则由
 * {@link com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver}
 * 在这些原始视图上二次过滤完成。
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
     * 值由 {@link #collectConstructors(Class)} 生成，语义同 Hutool
     * {@code ReflectUtil#getConstructors}：仅目标类自身声明的全部构造器，包含 private。
     * 构造器不继承，因此不涉及父类链。
     */
    private static final LoadingCache<Class<?>, List<Constructor<?>>> CONSTRUCTORS_CACHE =
            newCache(ReflectUtil::collectConstructors);

    private ReflectUtil() {
    }

    /**
     * 返回目标类自身声明的字段。
     * <p>
     * 语义同 Hutool {@code ReflectUtil#getFieldsDirectly(clazz, false)}：
     * 从 {@link #getFields(Class)} 的原始视图中按 {@code declaringClass == beanClass} 过滤。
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
     * 语义同 Hutool {@code ReflectUtil#getFields}：子类字段在前，父类字段在后。
     * 包含 private/static/transient/synthetic 字段；父子类同名字段同时存在。
     * 该结果是缓存中的原始视图，调用方不可修改。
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
     * 语义同 Hutool {@code ReflectUtil#getFieldsDirectly(clazz, withSuperClassFields)}：
     * <ul>
     *   <li>{@code true}：直接返回 {@link #getFields(Class)} 的原始视图；</li>
     *   <li>{@code false}：只保留声明类等于 beanClass 的字段。</li>
     * </ul>
     * 过滤结果不缓存。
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
     * 语义同 Hutool {@code ReflectUtil#getMethodsDirectly(clazz, false, false)}。
     * 只包含声明类等于 beanClass 的方法；不包含父类方法、Object 方法和接口默认方法。
     *
     * @param beanClass 目标类，非 null
     * @return 不可变方法列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Method> getDeclaredMethods(Class<?> beanClass) {
        return getMethodsDirectly(beanClass, false, false);
    }

    /**
     * 返回 Hutool 语义的方法原始视图。
     * <p>
     * 对于普通类，包含：目标类及父类链声明的方法、各级类实现的接口默认方法、Object 方法。
     * 包含 private/static/bridge 方法，按 {@link #methodUniqueKey(Method)} 去重。
     * 对于接口类型，直接使用 {@code Class#getMethods()}。
     * 该结果是缓存中的原始视图，调用方不可修改。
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
     * 语义同 Hutool {@code ReflectUtil#getMethodsDirectly(clazz, withSupers, withMethodFromObject)}：
     * <ul>
     *   <li>总是保留 beanClass 自身声明的方法；</li>
     *   <li>{@code withSupers=false} 时只保留 beanClass 自身声明的方法；</li>
     *   <li>{@code withSupers=true} 时额外保留父类链方法和 beanClass 可Assignable的接口方法；</li>
     *   <li>{@code withMethodFromObject=false} 时移除 Object 声明的方法。</li>
     * </ul>
     * 注意：过滤结果不缓存，所有判断都基于 {@link #getMethods(Class)} 的原始视图。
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
     * 语义同 Hutool {@code ReflectUtil#getConstructors}：包含 public/protected/包私有/private。
     * 构造器不继承，因此父类构造器不会出现。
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
     * 与 {@link #getConstructors(Class)} 完全等价，是为了与 Hutool/ByteBean 常见命名保持一致。
     *
     * @param beanClass 目标类，非 null
     * @return 不可变构造器列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Constructor<?>> getDeclaredConstructors(Class<?> beanClass) {
        return getConstructors(beanClass);
    }

    /**
     * 直接反射获取构造器列表，不读缓存。
     * <p>
     * 语义同 Hutool {@code ReflectUtil#getConstructorsDirectly}，返回列表仍是不可变的。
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
     * 与 Hutool ReflectUtil 的接口默认方法收集策略一致。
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
     * 生成 Hutool ReflectUtil 风格的方法唯一键。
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
                .build(key -> loader.apply(key));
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
