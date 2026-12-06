package com.github.archtiger.bytebean.core.support.utils;

import com.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import com.github.archtiger.bytebean.shaded.caffeine.cache.LoadingCache;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.Function;

/**
 * 反射工具类，提供反射数据的收集、过滤与缓存。
 * <p>
 * 设计约定：
 * <ul>
 *   <li>字段、方法、构造器各自只缓存一份原始反射视图，不为不同可见性或继承组合重复建缓存；</li>
 *   <li>对外方法从原始视图按自身行为语义过滤返回，过滤结果不缓存；</li>
 *   <li>所有返回的列表都是不可变列表；</li>
 *   <li>缓存使用 Caffeine 弱键弱值：条目随目标 Class 生命周期回收，值为弱引用、GC 后按需重建，不长时间占用反射元数据。</li>
 * </ul>
 *
 * @author archtiger
 */
public final class ReflectUtil {

    /**
     * 字段原始视图缓存：目标类及父类链全部字段，子类在前、父类在后，包含 private/static/transient/synthetic。
     */
    private static final LoadingCache<Class<?>, List<Field>> FIELDS_CACHE =
            newCache(ReflectUtil::collectFields);

    /**
     * 方法原始视图缓存：目标类及父类链声明的方法、接口默认方法，按 methodUniqueKey 去重，子类优先。
     */
    private static final LoadingCache<Class<?>, List<Method>> METHODS_CACHE =
            newCache(ReflectUtil::collectMethods);

    /**
     * 构造器原始视图缓存：目标类自身声明的全部构造器，包含 private。构造器不继承，不涉及父类链。
     */
    private static final LoadingCache<Class<?>, List<Constructor<?>>> CONSTRUCTORS_CACHE =
            newCache(ReflectUtil::collectConstructors);

    private ReflectUtil() {
    }

    /**
     * 返回目标类自身声明的字段（不含父类字段）。
     *
     * @param beanClass 目标类，非 null
     * @return 不可变字段列表；无声明字段时为空列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Field> getDeclaredFields(Class<?> beanClass) {
        return getFieldsDirectly(beanClass, false);
    }

    /**
     * 返回目标类及父类链的全部字段（子类在前、父类在后）。
     * 包含 private/static/transient/synthetic，父子同名字段同时保留不做去重。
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
     *
     * @param beanClass            目标类，非 null
     * @param withSuperClassFields 是否包含父类字段；true 返回原始视图，false 只保留声明类等于 beanClass 的字段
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
     * 返回目标类自身声明的方法（不含父类方法、Object 方法和接口默认方法）。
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
     * 普通类：目标类及父类链声明的方法、接口默认方法和 Object 方法；
     * 接口类型：直接返回 {@code beanClass.getMethods()}。
     * 按 methodUniqueKey 去重，子类声明优先。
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
     * 返回目标类自身声明的全部构造器。包含 public/protected/包私有/private。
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
     * 别名，与 {@link #getConstructors(Class)} 行为完全一致。
     * 构造器只有声明视图，没有继承视图。
     *
     * @param beanClass 目标类，非 null
     * @return 不可变构造器列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Constructor<?>> getDeclaredConstructors(Class<?> beanClass) {
        return getConstructors(beanClass);
    }

    /**
     * 直接反射获取目标类自身声明的全部构造器，不读缓存。每次调用都会重新反射。
     *
     * @param beanClass 目标类，非 null
     * @return 不可变构造器列表
     * @throws NullPointerException beanClass 为 null 时抛出
     */
    public static List<Constructor<?>> getConstructorsDirectly(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        return toList(beanClass.getDeclaredConstructors());
    }

    // 收集字段原始视图：沿父类链遍历，子类在前、父类在后
    private static List<Field> collectFields(Class<?> beanClass) {
        List<Field> fields = new ArrayList<>();
        Class<?> searchType = beanClass;
        while (searchType != null) {
            Collections.addAll(fields, searchType.getDeclaredFields());
            searchType = searchType.getSuperclass();
        }
        return List.copyOf(fields);
    }

    // 收集方法原始视图：接口直接 getMethods()，普通类沿父类链 + 接口默认方法，按 methodUniqueKey 去重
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

    // 收集构造器原始视图：仅目标类自身声明
    private static List<Constructor<?>> collectConstructors(Class<?> beanClass) {
        return toList(beanClass.getDeclaredConstructors());
    }

    // 收集指定类直接实现接口中的默认方法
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

    private static boolean isInSuperChain(Class<?> declaringClass, Class<?> beanClass) {
        for (Class<?> current = beanClass; current != null; current = current.getSuperclass()) {
            if (current == declaringClass) {
                return true;
            }
        }
        return false;
    }

    // 方法唯一键：返回类型#方法名:参数类型1,参数类型2...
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

    // 反射列表不常驻：弱键弱值让值被 GC 后下次访问重算，条目随 Class 卸载清理
    private static <T> LoadingCache<Class<?>, List<T>> newCache(Function<Class<?>, List<T>> loader) {
        return Caffeine.newBuilder()
                .weakKeys()
                .weakValues()
                .build(loader::apply);
    }

    private static <T> List<T> toList(T[] values) {
        return List.copyOf(Arrays.asList(values));
    }
}
