package com.github.archtiger.bytebean.core.support.utils;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Copyright (c) 2026 DaJu. All rights reserved.
 *
 * @author : LiXin
 * @description : 这里填写类的作用描述
 * @date : 2026/12/03 11:51
 */
public class ReflectUtil {

    /**
     * 子类及父类声明的全部字段，包含 private、static 字段。
     */
    private static final LoadingCache<Class<?>, List<Field>> DECLARED_FIELDS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build(ReflectUtil::collectDeclaredFields);

    /**
     * Class 键与构造方法列表值均使用弱引用，避免缓存阻止类卸载。
     */
    private static final LoadingCache<Class<?>, List<Constructor<?>>> DECLARED_CONSTRUCTORS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build(ReflectUtil::collectDeclaredConstructors);

    /**
     * 子类及父类声明的全部方法，包含 private、static、桥接方法。
     */
    private static final LoadingCache<Class<?>, List<Method>> DECLARED_METHODS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build(ReflectUtil::collectDeclaredMethods);

    /**
     * 获取指定类及其所有父类声明的字段（包含 private、static 字段）。
     *
     * @param targetClass 目标类
     * @return 不可变字段列表，子类字段在前，父类字段在后
     */
    public static List<Field> getDeclaredFields(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return DECLARED_FIELDS_CACHE.get(targetClass);
    }

    /**
     * 获取指定类及其所有父类中声明为 public 的字段。
     *
     * @param targetClass 目标类
     * @return 不可变 public 字段列表
     */
    public static List<Field> getFields(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return filterPublicFields(DECLARED_FIELDS_CACHE.get(targetClass));
    }

    /**
     * 沿继承链收集目标类及所有父类声明的字段。
     *
     * @param targetClass 目标类
     * @return 不可变字段列表，子类字段在前，父类字段在后
     */
    private static List<Field> collectDeclaredFields(Class<?> targetClass) {
        List<Field> fields = new ArrayList<>();
        for (Class<?> current = targetClass; current != null; current = current.getSuperclass()) {
            Collections.addAll(fields, current.getDeclaredFields());
        }
        return List.copyOf(fields);
    }

    /**
     * 从全量字段中筛出 public 字段。
     *
     * @param declaredFields 全量字段列表
     * @return 不可变 public 字段列表
     */
    private static List<Field> filterPublicFields(List<Field> declaredFields) {
        List<Field> fields = new ArrayList<>();
        for (Field field : declaredFields) {
            if (Modifier.isPublic(field.getModifiers())) {
                fields.add(field);
            }
        }
        return List.copyOf(fields);
    }

    /**
     * 获取指定类声明的所有构造方法（包含 private）。
     * <p>
     * 语义同 {@link Class#getDeclaredConstructors()}，仅包含目标类自身声明的构造方法。
     * 结果通过 Caffeine 弱引用缓存，重复调用通常返回同一份不可变列表。
     *
     * @param targetClass 目标类
     * @return 不可变构造方法列表
     */
    public static List<Constructor<?>> getDeclaredConstructors(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return DECLARED_CONSTRUCTORS_CACHE.get(targetClass);
    }

    /**
     * 收集目标类自身声明的全部构造方法。
     *
     * @param targetClass 目标类
     * @return 不可变构造方法列表
     */
    private static List<Constructor<?>> collectDeclaredConstructors(Class<?> targetClass) {
        List<Constructor<?>> constructors = new ArrayList<>();
        Collections.addAll(constructors, targetClass.getDeclaredConstructors());
        return List.copyOf(constructors);
    }

    /**
     * 获取指定类及其所有父类声明的方法（包含 private、static、桥接方法）。
     *
     * @param targetClass 目标类
     * @return 不可变方法列表，子类方法在前，父类方法在后
     */
    public static List<Method> getDeclaredMethods(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return DECLARED_METHODS_CACHE.get(targetClass);
    }

    /**
     * 获取 public 方法视图：从全部方法中筛出 public 方法，按签名去重并保留子类声明。
     * <p>
     * 原始收集只遍历父类链，因此不包含接口中声明的方法。
     *
     * @param targetClass 目标类
     * @return 不可变 public 方法列表
     */
    public static List<Method> getMethods(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return filterPublicMethods(DECLARED_METHODS_CACHE.get(targetClass));
    }

    /**
     * 沿继承链收集目标类及所有父类声明的方法。
     *
     * @param targetClass 目标类
     * @return 不可变方法列表，子类方法在前，父类方法在后
     */
    private static List<Method> collectDeclaredMethods(Class<?> targetClass) {
        List<Method> methods = new ArrayList<>();
        for (Class<?> current = targetClass; current != null; current = current.getSuperclass()) {
            Collections.addAll(methods, current.getDeclaredMethods());
        }
        return List.copyOf(methods);
    }

    /**
     * 从全量方法中筛出 public 方法，按签名去重并保留子类声明。
     *
     * @param declaredMethods 全量方法列表
     * @return 不可变 public 方法列表
     */
    private static List<Method> filterPublicMethods(List<Method> declaredMethods) {
        Map<String, Method> methods = new LinkedHashMap<>();
        for (Method method : declaredMethods) {
            if (Modifier.isPublic(method.getModifiers())) {
                methods.putIfAbsent(methodSignature(method), method);
            }
        }
        return List.copyOf(methods.values());
    }

    /**
     * 生成方法签名，用于覆盖/隐藏方法的去重：方法名 + 参数类型 + 返回类型。
     *
     * @param method 目标方法
     * @return 方法签名字符串
     */
    private static String methodSignature(Method method) {
        StringBuilder signature = new StringBuilder(method.getName()).append('(');
        for (Class<?> parameterType : method.getParameterTypes()) {
            signature.append(parameterType.getName()).append(',');
        }
        return signature.append(')').append(method.getReturnType().getName()).toString();
    }
}
