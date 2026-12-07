package com.github.archtiger.bytebean.core.invoker.constructor;

import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.WrongMethodTypeException;
import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 基于 MethodHandle 的构造器调用器。
 * 当构造器数量过多导致字节码生成不可行时，作为回退策略使用。
 * 使用 asSpreader 支持可变参数调用，缓存索引 0 的构造器供无参 newInstance() 快速调用。
 */
public final class ConstructorHandleInvoker implements ConstructorInvoker {

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private final MethodHandle[] constructorHandles;

    private final Class<?>[][] constructorParameterTypes;

    private final MethodHandle defaultConstructorHandle;

    private ConstructorHandleInvoker(MethodHandle[] constructorHandles,
                                     MethodHandle defaultConstructorHandle,
                                     Class<?>[][] constructorParameterTypes) {
        this.constructorHandles = constructorHandles;
        this.defaultConstructorHandle = defaultConstructorHandle;
        this.constructorParameterTypes = constructorParameterTypes;
    }

    /**
     * @param targetClass 目标类
     * @return ConstructorHandleInvoker 实例
     */
    public static ConstructorHandleInvoker of(Class<?> targetClass) {
        final List<ConstructorAccessMeta> constructors = ByteBeanMemberResolver.resolveConstructors(targetClass);

        final Class<?>[][] constructorParameterTypes = constructors
                .stream()
                .map(ConstructorAccessMeta::constructor)
                .map(Constructor::getParameterTypes)
                .toArray(Class[][]::new);

        final MethodHandle[] constructorHandles = new MethodHandle[constructors.size()];
        try {
            final MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            for (int i = 0; i < constructors.size(); i++) {
                Constructor<?> constructor = constructors.get(i).constructor();
                if (constructor.getParameterCount() == 0) {
                    constructorHandles[i] = privateLookup.unreflectConstructor(constructor)
                            .asType(MethodType.methodType(Object.class));
                } else {
                    MethodHandle handle = privateLookup.unreflectConstructor(constructor);
                    if (constructor.isVarArgs()) {
                        handle = handle.asFixedArity();
                    }
                    constructorHandles[i] = handle.asSpreader(Object[].class, constructor.getParameterCount());
                }
            }
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }

        return new ConstructorHandleInvoker(constructorHandles, constructorHandles[0], constructorParameterTypes);
    }

    @Override
    public Object newInstance(int index, Object... args) {
        if (index < 0 || index >= constructorParameterTypes.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX + index);
        }

        final Class<?>[] paramTypes = constructorParameterTypes[index];
        if (paramTypes.length == 0) {
            return newInstance();
        }

        try {
            return constructorHandles[index].invoke(args);
        } catch (WrongMethodTypeException e) {
            // asSpreader 句柄在实参数量不符时抛 WrongMethodTypeException，对外按参数数量不符处理；
            // 引用类型不兼容与基本类型拆箱 null 走原 Throwable 分支，保留原异常语义
            throw wrongArgumentCount(args == null ? 0 : args.length, paramTypes.length);
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public Object newInstance() {
        try {
            return defaultConstructorHandle.invokeExact();
        } catch (WrongMethodTypeException e) {
            throw wrongArgumentCount(0, constructorParameterTypes[0].length);
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    private static IllegalArgumentException wrongArgumentCount(int actualCount, int expectedCount) {
        return new IllegalArgumentException(MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX + actualCount
                + MessagePrefixes.ARG_COUNT_EXPECTED_INFIX + expectedCount);
    }

}
