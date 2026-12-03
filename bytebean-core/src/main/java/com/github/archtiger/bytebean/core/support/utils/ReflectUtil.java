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
 * 反射工具类。
 * <p>
 * 字段、方法、构造器各自只缓存一份原始反射视图；
 * 对外方法按 Hutool ReflectUtil 的行为语义从原始视图中过滤返回。
 *
 * @author archtiger
 */
public final class ReflectUtil {

    /**
     * 字段原始视图：目标类及父类链全部字段，子类字段在前。
     */
    private static final LoadingCache<Class<?>, List<Field>> FIELDS_CACHE =
            newCache(ReflectUtil::collectFields);

    /**
     * 方法原始视图：目标类、父类链、Object 方法及接口默认方法，按 Hutool 规则去重。
     */
    private static final LoadingCache<Class<?>, List<Method>> METHODS_CACHE =
            newCache(ReflectUtil::collectMethods);

    /**
     * 构造器原始视图：目标类自身声明的全部构造器。
     */
    private static final LoadingCache<Class<?>, List<Constructor<?>>> CONSTRUCTORS_CACHE =
            newCache(ReflectUtil::collectConstructors);

    private ReflectUtil() {
    }

    /**
     * 语义同 Hutool ReflectUtil#getFieldsDirectly(clazz, false)：仅目标类自身声明字段。
     *
     * @param beanClass 目标类
     * @return 不可变字段列表
     */
    public static List<Field> getDeclaredFields(Class<?> beanClass) {
        return getFieldsDirectly(beanClass, false);
    }

    /**
     * 语义同 Hutool ReflectUtil#getFields：目标类及父类链全部字段，子类字段在前。
     *
     * @param beanClass 目标类
     * @return 不可变字段列表
     */
    public static List<Field> getFields(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        return FIELDS_CACHE.get(beanClass);
    }

    /**
     * 语义同 Hutool ReflectUtil#getFieldsDirectly(clazz, withSuperClassFields)。
     *
     * @param beanClass            目标类
     * @param withSuperClassFields 是否包含父类字段
     * @return 不可变字段列表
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
     * 语义同 Hutool ReflectUtil#getMethodsDirectly(clazz, false, false)：目标类自身声明方法。
     *
     * @param beanClass 目标类
     * @return 不可变方法列表
     */
    public static List<Method> getDeclaredMethods(Class<?> beanClass) {
        return getMethodsDirectly(beanClass, false, false);
    }

    /**
     * 语义同 Hutool ReflectUtil#getMethods：目标类、父类链、Object 及接口默认方法。
     *
     * @param beanClass 目标类
     * @return 不可变方法列表
     */
    public static List<Method> getMethods(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        return METHODS_CACHE.get(beanClass);
    }

    /**
     * 语义同 Hutool ReflectUtil#getMethodsDirectly(clazz, withSupers, withMethodFromObject)。
     *
     * @param beanClass            目标类
     * @param withSupers           是否包含父类或接口方法
     * @param withMethodFromObject 是否包含 Object 方法
     * @return 不可变方法列表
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
     * 语义同 Hutool ReflectUtil#getConstructors：目标类自身声明的全部构造器。
     *
     * @param beanClass 目标类
     * @return 不可变构造器列表
     */
    public static List<Constructor<?>> getConstructors(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        return CONSTRUCTORS_CACHE.get(beanClass);
    }

    /**
     * 语义同 Hutool ReflectUtil#getConstructors：目标类自身声明的全部构造器。
     *
     * @param beanClass 目标类
     * @return 不可变构造器列表
     */
    public static List<Constructor<?>> getDeclaredConstructors(Class<?> beanClass) {
        return getConstructors(beanClass);
    }

    /**
     * 语义同 Hutool ReflectUtil#getConstructorsDirectly：直接反射获取，无缓存。
     *
     * @param beanClass 目标类
     * @return 不可变构造器列表
     */
    public static List<Constructor<?>> getConstructorsDirectly(Class<?> beanClass) {
        Objects.requireNonNull(beanClass, "beanClass must not be null");
        return toList(beanClass.getDeclaredConstructors());
    }

    private static List<Field> collectFields(Class<?> beanClass) {
        List<Field> fields = new ArrayList<>();
        Class<?> searchType = beanClass;
        while (searchType != null) {
            Collections.addAll(fields, searchType.getDeclaredFields());
            searchType = searchType.getSuperclass();
        }
        return List.copyOf(fields);
    }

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

    private static List<Constructor<?>> collectConstructors(Class<?> beanClass) {
        return toList(beanClass.getDeclaredConstructors());
    }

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

    private static <T> LoadingCache<Class<?>, List<T>> newCache(Function<Class<?>, List<T>> loader) {
        return Caffeine.newBuilder()
                .weakKeys()
                .weakValues()
                .build(key -> loader.apply(key));
    }

    private static <T> List<T> toList(T[] values) {
        return List.copyOf(Arrays.asList(values));
    }
}
