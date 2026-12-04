package com.github.archtiger.bytebean.core.support.resolver;

import com.github.archtiger.bytebean.core.support.model.ConstructorAccess;
import com.github.archtiger.bytebean.core.support.model.FieldAccess;
import com.github.archtiger.bytebean.core.support.model.MethodAccess;
import com.github.archtiger.bytebean.core.support.utils.ReflectUtil;
import net.bytebuddy.jar.asm.Type;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * ByteBean 成员解析器。
 * <p>
 * 将 {@link ReflectUtil} 收集的原始反射数据按 ByteBean 规则解析为带稳定索引的成员列表：
 * 字段附带读写权限（{@link FieldAccess}），方法附带调用权限（{@link MethodAccess}），构造器按固定规则排序。
 * 同一目标类的索引空间跨调用一致。
 *
 * @author ZIJIDELU
 */
public final class ByteBeanMemberResolver {

    private ByteBeanMemberResolver() {
    }

    /**
     * 解析字段访问元数据，按索引顺序排列。
     * <p>
     * 数据来源为 {@link ReflectUtil#getFields(Class)} 的缓存结果（含目标类及父类的全部字段），
     * 在此一次性应用操作规则：
     * <ul>
     *   <li>排除 static、transient、synthetic 字段；</li>
     *   <li>排除父类 private 字段（JVM nest 不跨继承链）；</li>
     *   <li>子类与父类同名字段时保留子类声明；</li>
     *   <li>final 字段可读，但 {@link FieldAccess#writable()} 为 false。</li>
     * </ul>
     * 排序规则：按字段名，再按类型描述符，保证索引稳定。
     *
     * @param targetClass 目标类
     * @return 字段访问元数据列表；无可用字段时返回空列表
     */
    public static List<FieldAccess> resolveFields(Class<?> targetClass) {
        final List<Field> declaredFields = ReflectUtil.getFields(targetClass);
        if (declaredFields.isEmpty()) {
            return Collections.emptyList();
        }

        // 缓存列表按继承链顺序排列（子类在前），首次出现的同名字段即为子类声明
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
            // 同名字段只保留首次出现的（子类声明）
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
     * 解析方法访问元数据，按索引顺序排列。
     * <p>
     * 数据来源为 {@link ReflectUtil#getMethods(Class)} 的 Hutool 语义原始视图，
     * 在此一次性应用 ByteBean 操作规则：仅保留 public 实例方法，排除 Object 类方法。
     * 排序规则：按方法名，再按方法描述符。
     * <p>
     * 排序契约：返回列表的顺序是下游 {@code MethodGroup} 分桶和索引分配的基础。
     * {@code MethodGroup} 会按该顺序把方法追加到各参数数量桶，并依赖稳定排序保持
     * “方法名 + 描述符”的相对顺序，因此这里不能随意调整排序规则。
     *
     * @param targetClass 目标类
     * @return 按“方法名 + 方法描述符”排序的方法访问元数据列表；无可用方法时返回空列表
     */
    public static List<MethodAccess> resolveMethods(Class<?> targetClass) {
        final List<Method> methods = ReflectUtil.getMethods(targetClass);
        if (methods.isEmpty()) {
            return Collections.emptyList();
        }

        final List<MethodAccess> methodList = new ArrayList<>();
        for (Method method : methods) {
            final int modifiers = method.getModifiers();
            final Class<?> declaringClass = method.getDeclaringClass();
            // 只保留 public 实例方法，排除 Object 类方法；接口默认方法按普通实例方法处理
            final boolean invokable = Modifier.isPublic(modifiers)
                    && !Modifier.isStatic(modifiers)
                    && !Modifier.isPrivate(modifiers)
                    && declaringClass != Object.class;
            // 不可调用的方法不进入索引空间
            if (invokable) {
                methodList.add(new MethodAccess(method, invokable));
            }
        }

        // 按“方法名 + 描述符”排序：该顺序会被 MethodGroup 直接继承，用于确定全局索引顺序。
        // 下游的 0/1 参桶会在此基础上按类型权重做稳定排序，因此这里的相对顺序不能被破坏。
        methodList.sort(Comparator
                .comparing((MethodAccess access) -> access.method().getName())
                .thenComparing(access -> Type.getMethodDescriptor(access.method()))
        );

        return methodList;
    }

    /**
     * 解析构造器访问元数据，按索引顺序排列。
     * <p>
     * 包含目标类自身声明的全部构造器，排除 private 构造器（构造器不继承，故不涉及父类）。
     * 排序规则：先按参数数量，再按构造器描述符；无参构造器排在最前，索引为 0。
     *
     * @param targetClass 目标类
     * @return 构造器访问元数据列表；无可用构造器时返回空列表
     */
    public static List<ConstructorAccess> resolveConstructors(Class<?> targetClass) {
        final List<Constructor<?>> constructors = ReflectUtil.getDeclaredConstructors(targetClass);
        if (constructors.isEmpty()) {
            return Collections.emptyList();
        }

        final List<ConstructorAccess> constructorList = new ArrayList<>();
        for (Constructor<?> constructor : constructors) {
            final boolean invokable = !Modifier.isPrivate(constructor.getModifiers());
            // 不可调用的构造器不进入索引空间
            if (invokable) {
                constructorList.add(new ConstructorAccess(constructor, invokable));
            }
        }

        // 排序规则: 先按参数数量排序，再按参数类型描述符排序
        constructorList.sort(Comparator
                .comparing((ConstructorAccess access) -> access.constructor().getParameterTypes().length)
                .thenComparing(access -> Type.getConstructorDescriptor(access.constructor()))
        );

        return constructorList;
    }
}
