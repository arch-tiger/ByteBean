package com.github.archtiger.bytebean.core.support.utils;

import com.github.archtiger.bytebean.core.support.model.FieldAccess;
import net.bytebuddy.jar.asm.Type;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 反射工具类
 * <p>
 * 提供获取类中字段、方法和构造器的工具方法。
 *
 * @author ZIJIDELU
 */
public class ByteBeanMemberUtil {

    /**
     * 私有构造函数，防止实例化。
     */
    private ByteBeanMemberUtil() {
    }

    /**
     * 获取指定类的字段访问元数据集合。
     * <p>
     * 字段来源为 {@link ReflectUtil#getDeclaredFields(Class)} 的缓存结果，包含目标类及父类的全部字段，
     * 在此一次性应用字段操作规则：排除 static、transient、synthetic、父类 private 字段；
     * 其余字段均可读，final 字段标记为不可写。子类的同名字段优先于父类字段。
     * 排序规则固定，保证字段索引稳定。
     *
     * @param targetClass 目标类
     * @return 字段访问元数据列表，按索引顺序排列
     */
    public static List<FieldAccess> getFields(Class<?> targetClass) {
        final List<Field> declaredFields = ReflectUtil.getDeclaredFields(targetClass);
        if (declaredFields.isEmpty()) {
            return Collections.emptyList();
        }

        // 子类字段在前，父类字段在后；同名字段保留子类声明
        final Set<String> seenNames = new HashSet<>();
        final List<FieldAccess> fieldList = new ArrayList<>();
        for (Field field : declaredFields) {
            final int modifiers = field.getModifiers();
            // 不可读字段不进入索引空间
            if (Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers) || field.isSynthetic()) {
                continue;
            }
            // 父类 private 字段对子类不可见，JVM nest 不跨继承链
            if (field.getDeclaringClass() != targetClass && Modifier.isPrivate(modifiers)) {
                continue;
            }
            if (!seenNames.add(field.getName())) {
                continue;
            }
            fieldList.add(new FieldAccess(field, !Modifier.isFinal(modifiers)));
        }

        // 排序规则: 先按字段名排序，再按字段类型描述符排序
        // 例如: int a, long b, int c 会被排序为: a, c, b
        fieldList.sort(Comparator
                .comparing((FieldAccess access) -> access.field().getName())
                .thenComparing(access -> Type.getDescriptor(access.field().getType()))
        );

        return fieldList;
    }

    /**
     * 获取指定类的方法集合
     * <p>
     * 获取当前类及父类所有，非static，非private方法。
     *
     * @param targetClass 目标类
     * @return Method 方法列表
     */
    public static List<Method> getMethods(Class<?> targetClass) {
        List<Method> methods = ReflectUtil.getMethods(targetClass);
        if (methods.isEmpty()) {
            return Collections.emptyList();
        }

        List<Method> methodList = new ArrayList<>();
        for (Method method : methods) {
            // 跳过 java.lang.Object
            if (method.getDeclaringClass() == Object.class) {
                continue;
            }

            // 跳过静态方法
            if (Modifier.isStatic(method.getModifiers())) {
                continue;
            }

            // 跳过私有方法
            if (Modifier.isPrivate(method.getModifiers())) {
                continue;
            }

            methodList.add(method);
        }

        methodList.sort(Comparator
                .comparing(Method::getName)
                .thenComparing(m -> Type.getMethodDescriptor(m))
        );

        return methodList;
    }

    /**
     * 获取指定类的构造方法集合
     * <p>
     * 获取当前类所有，非private构造方法。
     *
     * @param targetClass 目标类
     * @return Constructor 构造方法列表
     */
    public static List<Constructor<?>> getConstructors(Class<?> targetClass) {
        Constructor<?>[] constructors = targetClass.getDeclaredConstructors();
        if (constructors.length == 0) {
            return Collections.emptyList();
        }

        List<Constructor<?>> constructorList = new ArrayList<>();
        for (Constructor<?> constructor : constructors) {
            // 跳过私有构造方法
            if (Modifier.isPrivate(constructor.getModifiers())) {
                continue;
            }

            constructorList.add(constructor);
        }

        // 排序规则: 先按参数数量排序，再按参数类型描述符排序
        constructorList.sort(Comparator
                .comparing((Constructor<?> c) -> c.getParameterTypes().length)
                .thenComparing(Type::getConstructorDescriptor)
        );

        return constructorList;
    }
}
