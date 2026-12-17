package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Stream;

/**
 * 反射工具类，提供反射数据的收集、过滤与缓存。
 * <p>
 * 设计约定：
 * <ul>
 *   <li>字段、方法、构造器各自只缓存一份原始反射视图，不为不同可见性或继承组合重复建缓存；</li>
 *   <li>收集到的反射成员统一尝试开启访问；模块未开放时保留原对象，由下游访问检查决定是否可用；</li>
 *   <li>对外方法从原始视图按自身行为语义过滤返回，过滤结果不缓存；</li>
 *   <li>所有返回的列表都是不可变列表；</li>
 *   <li>缓存为弱键弱值的 Caffeine 缓存：成员反向强引用声明类，只弱化键不足以让 Class 卸载，
 *       故键值都弱引用；条目被回收后按同一收集逻辑重建。</li>
 * </ul>
 *
 * @author archtiger
 */
public final class ReflectUtil {
    private ReflectUtil() {
    }

    private static final Cache<Class<?>, List<Field>> FIELDS_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private static final Cache<Class<?>, List<Method>> METHODS_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private static final Cache<Class<?>, List<Constructor<?>>> CONSTRUCTORS_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 零长参数数组：零长不可写元素，可安全共享。
     */
    public static final Object[] EMPTY_PARAMS = new Object[0];

    /**
     * 零长参数类型数组：零长不可写元素，可安全共享。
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
     * 返回目标类及父类链声明的全部字段（子类在前、父类在后），行为对齐 Hutool
     * {@code ReflectUtil.getFields}：包含 private/static/transient/synthetic，
     * 父子同名字段同时保留不做去重。可见性过滤由调用方按需完成。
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
     * 返回目标类及父类链声明的方法、接口默认方法和 Object 方法，行为对齐 Hutool
     * {@code ReflectUtil.getMethods}：不做可见性过滤，包含 private/static/synthetic，
     * 并按「返回类型#方法名#参数类型」去重——被覆写的父类方法不保留，协变覆写的桥接方法并存。
     * <p>
     * 接口类型直接返回 {@code targetClass.getMethods()}。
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
     * 返回目标类自身声明的全部构造器，行为对齐 Hutool {@code ReflectUtil.getConstructors}
     * （其底层即 {@code Class#getDeclaredConstructors()}）：不按可见性过滤、含 private；
     * 构造器不继承，无继承视图，Hutool 亦无 getDeclared 区分入口。
     *
     * @param targetClass 目标类，非 null
     * @return 不可变构造器列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<Constructor<?>> getConstructors(Class<?> targetClass) {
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
        return getConstructors(targetClass).stream()
                .filter(constructor -> constructor.getParameterCount() == 0)
                .findFirst()
                .orElse(null);
    }

    private static List<Field> collectFields(Class<?> targetClass) {
        return Stream.<Class<?>>iterate(targetClass, Objects::nonNull, Class::getSuperclass)
                .flatMap(type -> Arrays.stream(type.getDeclaredFields()))
                .peek(AccessibleObject::trySetAccessible)
                .toList();
    }

    private static List<Method> collectMethods(Class<?> targetClass) {
        if (targetClass.isInterface()) {
            return Arrays.stream(targetClass.getMethods())
                    .peek(AccessibleObject::trySetAccessible)
                    .toList();
        }
        final Set<String> seenKeys = new HashSet<>();
        return Stream.<Class<?>>iterate(targetClass, Objects::nonNull, Class::getSuperclass)
                .flatMap(type -> Stream.concat(Arrays.stream(type.getDeclaredMethods()),
                        getDefaultMethodsFromInterface(type)))
                .filter(method -> seenKeys.add(uniqueKey(method)))
                .peek(AccessibleObject::trySetAccessible)
                .toList();
    }

    // 去重键不含声明类：父子同签名同返回值只留子类，协变桥接因返回类型不同并存
    private static String uniqueKey(Method method) {
        final StringBuilder key = new StringBuilder()
                .append(method.getReturnType().getName())
                .append('#')
                .append(method.getName());
        final Class<?>[] parameterTypes = method.getParameterTypes();
        for (int i = 0; i < parameterTypes.length; i++) {
            key.append(i == 0 ? ':' : ',').append(parameterTypes[i].getName());
        }
        return key.toString();
    }

    private static List<Constructor<?>> collectConstructors(Class<?> targetClass) {
        return Arrays.stream(targetClass.getDeclaredConstructors())
                .peek(AccessibleObject::trySetAccessible)
                .toList();
    }

    // 只查直接实现的接口
    private static Stream<Method> getDefaultMethodsFromInterface(Class<?> targetClass) {
        return Arrays.stream(targetClass.getInterfaces())
                .flatMap(interfaceClass -> Arrays.stream(interfaceClass.getMethods()))
                .filter(method -> !Modifier.isAbstract(method.getModifiers()));
    }
}
