package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * 反射工具类，提供反射数据的收集、过滤与缓存。
 * <p>
 * 设计约定：
 * <ul>
 *   <li>字段、方法、构造器各自只缓存一份原始反射视图，不为不同可见性或继承组合重复建缓存；</li>
 *   <li>收集到的反射成员统一尝试开启访问；模块未开放时保留原对象，由下游访问检查决定是否可用；</li>
 *   <li>对外方法从原始视图按自身行为语义过滤返回，过滤结果不缓存；</li>
 *   <li>所有返回的列表都是不可变列表；</li>
 *   <li>缓存为弱键弱值的 Caffeine 缓存：键为 Class，值为反射成员列表而成员反向强引用声明类，
 *       只弱化键不足以让 Class 卸载，因此键值都弱引用；条目被回收后按同一收集逻辑重建。</li>
 * </ul>
 *
 * @author archtiger
 */
public final class ReflectUtil {

    /**
     * 字段原始视图缓存：目标类及父类链全部字段，子类在前、父类在后，包含 private/static/transient/synthetic。
     */
    private static final Cache<Class<?>, List<Field>> FIELDS_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 方法原始视图缓存：目标类及父类链声明的方法、接口默认方法；父子同签名方法全部保留，子类在前，
     * 同一方法对象沿父类链与多层接口重复出现时只保留首次出现。
     */
    private static final Cache<Class<?>, List<Method>> METHODS_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 构造器原始视图缓存：目标类自身声明的全部构造器，包含 private。构造器不继承，不涉及父类链。
     */
    private static final Cache<Class<?>, List<Constructor<?>>> CONSTRUCTORS_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private ReflectUtil() {
    }

    /**
     * 共享零长参数数组：无参调用的共享载体，零长不可写元素，可安全共享。
     */
    public static final Object[] EMPTY_PARAMS = new Object[0];

    /**
     * 共享零长参数类型数组：无参成员查询的共享载体，零长不可写元素，可安全共享。
     */
    public static final Class<?>[] EMPTY_PARAM_TYPES = new Class<?>[0];

    /**
     * 返回目标类自身声明的字段（不含父类字段），包含 private/static/transient/synthetic。
     *
     * @param targetClass 目标类，非 null
     * @return 不可变字段列表；无声明字段时为空列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<Field> getDeclaredFields(Class<?> targetClass) {
        return getFields(targetClass).stream()
                .filter(field -> field.getDeclaringClass() == targetClass)
                .toList();
    }

    /**
     * 返回目标类及父类链声明的全部字段（子类在前、父类在后）。
     * 包含 private/static/transient/synthetic，父子同名字段同时保留不做去重。
     *
     * @param targetClass 目标类，非 null
     * @return 不可变字段列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<Field> getFields(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return FIELDS_CACHE.get(targetClass, ReflectUtil::collectFields);
    }

    /**
     * 返回目标类自身声明的方法（不含父类方法、Object 方法和接口默认方法），包含 private/static/synthetic。
     *
     * @param targetClass 目标类，非 null
     * @return 不可变方法列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<Method> getDeclaredMethods(Class<?> targetClass) {
        return getMethods(targetClass).stream()
                .filter(method -> method.getDeclaringClass() == targetClass)
                .toList();
    }

    /**
     * 返回目标类及父类链声明的方法、接口默认方法和 Object 方法。
     * <p>
     * 接口类型直接返回 {@code targetClass.getMethods()}。父子同签名方法全部保留，子类声明在前；
     * 同一方法对象只保留首次出现。
     *
     * @param targetClass 目标类，非 null
     * @return 不可变方法列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<Method> getMethods(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return METHODS_CACHE.get(targetClass, ReflectUtil::collectMethods);
    }

    /**
     * 构造器不继承，两个入口返回同一份声明视图（与 {@link #getDeclaredConstructors(Class)} 等价）。
     *
     * @param targetClass 目标类，非 null
     * @return 不可变构造器列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<Constructor<?>> getConstructors(Class<?> targetClass) {
        return getDeclaredConstructors(targetClass);
    }

    /**
     * 返回目标类自身声明的全部构造器。包含 public/protected/包私有/private。
     *
     * @param targetClass 目标类，非 null
     * @return 不可变构造器列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<Constructor<?>> getDeclaredConstructors(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return CONSTRUCTORS_CACHE.get(targetClass, ReflectUtil::collectConstructors);
    }

    /**
     * 返回目标类自身声明的无参构造器，不限可见性。
     *
     * @param targetClass 目标类，非 null
     * @return 无参构造器；不存在时返回 {@code null}
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static Constructor<?> getNoArgConstructor(Class<?> targetClass) {
        return getDeclaredConstructors(targetClass).stream()
                .filter(constructor -> constructor.getParameterCount() == 0)
                .findFirst()
                .orElse(null);
    }

    // 收集字段原始视图：沿父类链遍历，子类在前、父类在后
    private static List<Field> collectFields(Class<?> targetClass) {
        List<Field> fields = new ArrayList<>();
        Class<?> searchType = targetClass;
        while (searchType != null) {
            Collections.addAll(fields, searchType.getDeclaredFields());
            searchType = searchType.getSuperclass();
        }
        fields.forEach(AccessibleObject::trySetAccessible);
        return List.copyOf(fields);
    }

    // 收集方法原始视图：接口直接 getMethods()，普通类沿父类链 + 接口默认方法
    private static List<Method> collectMethods(Class<?> targetClass) {
        List<Method> methods;
        if (targetClass.isInterface()) {
            methods = toList(targetClass.getMethods());
        } else {
            Set<Method> result = new LinkedHashSet<>();
            Class<?> searchType = targetClass;
            while (searchType != null) {
                Collections.addAll(result, searchType.getDeclaredMethods());
                result.addAll(getDefaultMethodsFromInterface(searchType));
                searchType = searchType.getSuperclass();
            }
            methods = List.copyOf(result);
        }
        methods.forEach(AccessibleObject::trySetAccessible);
        return methods;
    }

    // 收集构造器原始视图：仅目标类自身声明
    private static List<Constructor<?>> collectConstructors(Class<?> targetClass) {
        List<Constructor<?>> constructors = toList(targetClass.getDeclaredConstructors());
        constructors.forEach(AccessibleObject::trySetAccessible);
        return constructors;
    }

    // 收集指定类直接实现接口中的默认方法
    private static List<Method> getDefaultMethodsFromInterface(Class<?> targetClass) {
        List<Method> result = new ArrayList<>();
        for (Class<?> interfaceClass : targetClass.getInterfaces()) {
            for (Method method : interfaceClass.getMethods()) {
                if (!Modifier.isAbstract(method.getModifiers())) {
                    result.add(method);
                }
            }
        }
        return result;
    }

    private static <T> List<T> toList(T[] values) {
        return List.copyOf(Arrays.asList(values));
    }
}
