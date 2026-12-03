package com.github.archtiger.bytebean.core;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import com.github.archtiger.bytebean.core.bytecode.constructor.ConstructorByteCodeInvokerGenerator;
import com.github.archtiger.bytebean.core.support.model.BytecodeGenerateResult;
import com.github.archtiger.bytebean.core.support.utils.ByteBeanMemberUtil;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.List;

/**
 * 构造器访问器Factory，提供构造器索引管理和缓存能力。
 * <p>
 * 该类继承自{@link ConstructorInvoker}，在提供构造器调用能力的同时，
 * 维护了构造器参数类型到索引的映射，并支持按目标类进行缓存。
 * <p>
 * <b>特点：</b>
 * <ul>
 *   <li>使用 Caffeine 弱引用缓存，避免内存泄漏</li>
 *   <li>支持通过参数类型获取构造器索引</li>
 *   <li>支持构造器重载的精确匹配</li>
 *   <li>根据构造器数量自动选择字节码或MethodHandle实现</li>
 * </ul>
 *
 * @author ZIJIDELU
 */
public class ConstructorInvokerFactory implements ConstructorInvoker {

    /**
     * ConstructorInvokerFactory缓存，按目标Class索引。
     * 使用 Caffeine 弱引用缓存，在目标 Class 被卸载时自动清除缓存。
     */
    private static final Cache<Class<?>, ConstructorInvokerFactory> CONSTRUCTOR_INVOKER_FACTORY_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 实际的构造器访问器实现，可能是字节码生成或MethodHandle实现。
     */
    private final ConstructorInvoker constructorInvoker;

    /**
     * 构造器参数类型数组，按索引顺序排列。
     * 每个元素是一个Class[]，表示对应索引构造器的参数类型列表。
     */
    private final Class<?>[][] constructorParameterTypes;

    private ConstructorInvokerFactory(ConstructorInvoker constructorInvoker, Class<?>[][] constructorParameterTypes) {
        this.constructorInvoker = constructorInvoker;
        this.constructorParameterTypes = constructorParameterTypes;
    }

    /**
     * 创建 ConstructorInvokerFactory 实例
     *
     * @param targetClass 目标类
     * @return ConstructorInvokerFactory 实例
     */
    public static ConstructorInvokerFactory of(Class<?> targetClass) {
        return CONSTRUCTOR_INVOKER_FACTORY_CACHE.get(targetClass, k -> {
            final List<Constructor<?>> constructors = ByteBeanMemberUtil.getConstructors(targetClass);
            // 没有可访问构造器时无法建立索引映射，也不存在可访问的成员，直接返回 null
            if (constructors.isEmpty()) {
                return null;
            }

            final Class<?>[][] constructorParameterTypes = constructors
                    .stream()
                    .map(Constructor::getParameterTypes)
                    .toArray(Class[][]::new);

            // 优先使用 ByteCode 策略；生成失败时回退到 MethodHandle 策略
            final BytecodeGenerateResult<Class<? extends ConstructorInvoker>> generateResult =
                    ConstructorByteCodeInvokerGenerator.generateClass(targetClass);
            if (generateResult.ok()) {
                try {
                    final Class<? extends ConstructorInvoker> invokerClass = generateResult.invokerClass();
                    final ConstructorInvoker constructorInvoker = invokerClass.getDeclaredConstructor().newInstance();
                    return new ConstructorInvokerFactory(constructorInvoker, constructorParameterTypes);
                } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                         NoSuchMethodException e) {
                    throw new RuntimeException(e);
                }
            }

            final ConstructorHandleInvoker constructorHandleInvoker = ConstructorHandleInvoker.of(targetClass);
            return new ConstructorInvokerFactory(constructorHandleInvoker, constructorParameterTypes);
        });

    }

    /**
     * 获取构造器索引
     *
     * @param paramTypes 构造器参数类型
     * @return 构造器索引
     */
    public int getConstructorIndex(Class<?>... paramTypes) {
        for (int i = 0, n = constructorParameterTypes.length; i < n; i++) {
            if (Arrays.equals(paramTypes, constructorParameterTypes[i])) {
                return i;
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 获取构造器索引
     *
     * @param constructor 构造器对象
     * @return 构造器索引，若不存在则返回 -1
     */
    public int getConstructorIndex(Constructor<?> constructor) {
        return getConstructorIndex(constructor.getParameterTypes());
    }

    /**
     * 获取构造器索引或抛出异常
     *
     * @param paramTypes 构造器参数类型
     * @return 构造器索引
     * @throws IllegalArgumentException 当构造器不存在时抛出
     */
    public int getConstructorIndexOrThrow(Class<?>... paramTypes) {
        int constructorIndex = getConstructorIndex(paramTypes);
        if (constructorIndex == ExceptionCode.INVALID_INDEX) {
            throw new IllegalArgumentException("Cannot find constructor with parameter types: ["
                    + Arrays.toString(paramTypes) + "]");
        }

        return constructorIndex;
    }

    @Override
    public Object newInstance(int index, Object... args) {
        return constructorInvoker.newInstance(index, args);
    }

    @Override
    public Object newInstance() {
        return constructorInvoker.newInstance();
    }
}
