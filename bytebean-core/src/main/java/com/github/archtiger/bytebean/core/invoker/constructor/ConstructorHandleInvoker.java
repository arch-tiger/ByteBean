package com.github.archtiger.bytebean.core.invoker.constructor;

import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 基于MethodHandle的构造器调用器，为大量构造器场景提供高性能调用能力。
 * <p>
 * 当类的构造器数量超过阈值（默认20）时，使用MethodHandle实现而非字节码生成。
 * <p>
 * <b>特点：</b>
 * <ul>
 *   <li>使用MethodHandle的asSpreader方法支持可变参数调用</li>
 *   <li>缓存索引 0 的构造器 Handle，供无参 newInstance() 快速调用</li>
 *   <li>相比反射调用，性能提升约2-3倍</li>
 * </ul>
 *
 * @author ZIJIDELU
 */
public final class ConstructorHandleInvoker implements ConstructorInvoker {

    /**
     * MethodHandles.Lookup实例，用于创建MethodHandle。
     */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 构造器MethodHandle数组，按构造器索引排列。
     * 无参构造器的Handle会被转换为返回Object类型。
     * 有参构造器的Handle使用asSpreader支持Object[]参数。
     */
    private final MethodHandle[] constructorHandles;

    private final Class<?>[][] constructorParameterTypes;

    /**
     * 索引 0 对应构造器的 MethodHandle，用于无参 newInstance() 快速调用。
     * 由构造器排序结果决定是否为无参构造器。
     */
    private final MethodHandle defaultConstructorHandle;

    private ConstructorHandleInvoker(MethodHandle[] constructorHandles,
                                     MethodHandle defaultConstructorHandle,
                                     Class<?>[][] constructorParameterTypes) {
        this.constructorHandles = constructorHandles;
        this.defaultConstructorHandle = defaultConstructorHandle;
        this.constructorParameterTypes = constructorParameterTypes;
    }

    /**
     * 创建基于MethodHandle的构造器调用器
     *
     * @param targetClass 目标类
     * @return ConstructorHandleInvoker 实例
     */
    public static ConstructorHandleInvoker of(Class<?> targetClass) {
        // 解析目标类的全部构造器，返回结果已按既定顺序排序；
        // 数组下标即为调用 newInstance(int, Object...) 时使用的构造器索引。
        final List<ConstructorAccessMeta> constructors = ByteBeanMemberResolver.resolveConstructors(targetClass);

        final Class<?>[][] constructorParameterTypes = constructors
                .stream()
                .map(ConstructorAccessMeta::constructor)
                .map(Constructor::getParameterTypes)
                .toArray(Class[][]::new);

        // 为每个构造器预分配一个 MethodHandle 槽位，下标与 constructors 一一对应。
        final MethodHandle[] constructorHandles = new MethodHandle[constructors.size()];
        try {
            // 获取带私有访问权限的 Lookup，以便解析 private/protected 等非公开构造器；
            // 约束：目标类必须与 LOOKUP 所在模块可互访，否则 privateLookupIn 抛出 IllegalAccessException。
            final MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            // 逐个构造器生成调用句柄，并按参数个数区分处理方式，保证调用端签名统一。
            for (int i = 0; i < constructors.size(); i++) {
                Constructor<?> constructor = constructors.get(i).constructor();
                if (constructor.getParameterCount() == 0) {
                    // 无参构造器：将句柄返回类型统一转为 Object，
                    // 便于 newInstance() 使用 invokeExact() 无反射调用（invokeExact 要求签名精确匹配）。
                    constructorHandles[i] = privateLookup.unreflectConstructor(constructor)
                            .asType(MethodType.methodType(Object.class));
                } else {
                    // 有参构造器：通过 asSpreader 把 Object[] 展开为构造器的形参列表，
                    // 使上层可用统一的 newInstance(index, Object... args) 传参；
                    // 约束：调用时 args 长度必须等于构造器参数个数，否则运行时抛错。
                    MethodHandle handle = privateLookup.unreflectConstructor(constructor);
                    // varargs 构造器（如 String...）：unreflectConstructor 默认产出 varargs collector，
                    // asSpreader 后仍保留 collector 语义，会把传入的数组元素错误地当作 varargs 元素逐个强转
                    // （传 String[] 实例时报 Cannot cast String[] to String）。
                    // 先 asFixedArity 固化为普通单参数 handle，asSpreader 后即按数组整体匹配，
                    // 与 README「varargs 按数组类型整体匹配、不展开」一致，且不增加每次调用开销。
                    if (constructor.isVarArgs()) {
                        handle = handle.asFixedArity();
                    }
                    constructorHandles[i] = handle.asSpreader(Object[].class, constructor.getParameterCount());
                }
            }
        } catch (IllegalAccessException e) {
            // 无法获取私有访问权限时终止构建，包装为运行时异常向上抛出。
            throw new RuntimeException(e);
        }

        // 索引 0 的句柄作为默认构造器句柄，供无参 newInstance() 快速调用；
        // 注意：此处依赖 resolveConstructors 的排序约定（索引 0 为无参构造器），
        // 若构造器列表为空将导致数组越界异常。
        return new ConstructorHandleInvoker(constructorHandles, constructorHandles[0], constructorParameterTypes);
    }

    @Override
    public Object newInstance(int index, Object... args) {
        if (index < 0 || index >= constructorParameterTypes.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX + index);
        }

        final Class<?>[] paramTypes = constructorParameterTypes[index];

        // 无参构造
        if (paramTypes.length == 0) {
            return newInstance();
        }

        try {
            // 统一调用方式：handle 在 of 阶段已被 asSpreader(Object[].class, n) 固化为
            // (Object[])Object 签名（varargs 构造器先 asFixedArity 消除了 collector 语义），
            // 因此直接 invoke(args) 即可；args 即 spreader 的源数组，参数个数不符时由
            // spreader 自身抛长度校验异常，类型不符由 JVM 强转失败暴露，无需额外校验开销。
            return constructorHandles[index].invoke(args);
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public Object newInstance() {
        try {
            return defaultConstructorHandle.invokeExact();
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

}
