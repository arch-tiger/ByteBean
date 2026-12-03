package com.github.archtiger.bytebean.core;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import com.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import com.github.archtiger.bytebean.core.bytecode.method.MethodInvokerGenerator;
import com.github.archtiger.bytebean.core.support.model.MethodGroup;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.archtiger.bytebean.core.support.model.MethodInvokerResult;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * 方法访问器Factory，提供方法索引管理和缓存能力。
 * <p>
 * 该类继承自{@link MethodInvoker}，在提供方法调用能力的同时，
 * 维护了方法名称和参数类型到索引的映射，并支持按目标类进行缓存。
 * <p>
 * <b>特点：</b>
 * <ul>
 *   <li>使用 Caffeine 弱引用缓存，避免内存泄漏</li>
 *   <li>支持通过方法名和参数类型获取索引</li>
 *   <li>支持方法重载的精确匹配</li>
 *   <li>根据方法数量自动选择字节码或MethodHandle实现</li>
 * </ul>
 *
 * @author ZIJIDELU
 * @since 1.0.0
 */
public final class MethodInvokerFactory implements MethodInvoker {

    /**
     * MethodInvokerFactory缓存，按目标Class索引。
     * 使用 Caffeine 弱引用缓存，在目标 Class 被卸载时自动清除缓存。
     */
    private static final Cache<Class<?>, MethodInvokerFactory> METHOD_INVOKER_FACTORY_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 实际的方法访问器实现，可能是字节码生成或MethodHandle实现。
     */
    private final MethodInvoker methodInvoker;

    /**
     * 方法名称数组，按索引顺序排列。
     */
    private final String[] methodNames;

    /**
     * 方法参数类型数组，按索引顺序排列。
     * 每个元素是一个Class[]，表示对应索引方法的参数类型列表。
     */
    private final Class<?>[][] methodParamTypes;

    private MethodInvokerFactory(MethodInvoker methodInvoker,
                                String[] methodNames,
                                Class<?>[][] methodParamTypes
    ) {
        this.methodNames = methodNames;
        this.methodParamTypes = methodParamTypes;
        this.methodInvoker = methodInvoker;
    }

    /**
     * 创建方法访问助手
     *
     * @param targetClass 目标类
     * @return MethodInvokerFactory 实例，若生成失败则返回 null
     */
    public static MethodInvokerFactory of(Class<?> targetClass) {
        return METHOD_INVOKER_FACTORY_CACHE.get(targetClass, k -> {
            final MethodGroup methodGroup = MethodGroup.of(targetClass);
            if (!methodGroup.ok()) {
                return null;
            }

            final String[] methodNames = new String[methodGroup.methodAllList().size()];
            final Class<?>[][] methodParamTypes = new Class<?>[methodGroup.methodAllList().size()][];
            for (int i = 0; i < methodGroup.methodAllList().size(); i++) {
                MethodIdentify methodIdentify = methodGroup.methodAllList().get(i);
                methodNames[i] = methodIdentify.method().getName();
                methodParamTypes[i] = methodIdentify.method().getParameterTypes();
            }

            // 若方法数量小于等于阈值,则使用 MethodInvokerGenerator 生成 MethodInvoker 实现类
            if (methodGroup.methodAllList().size() <= ByteBeanConstant.METHOD_SHARDING_THRESHOLD_VALUE) {
                final MethodInvokerResult generate = MethodInvokerGenerator.generate(targetClass);
                if (generate.ok()) {
                    try {
                        final MethodInvoker methodInvoker = generate.methodInvokerClass().getDeclaredConstructor().newInstance();
                        return new MethodInvokerFactory(methodInvoker, methodNames, methodParamTypes);
                    } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                             NoSuchMethodException e) {
                        throw new RuntimeException(e);
                    }
                }
            }

            // 否则,使用 MethodHandleInvoker 实现类
            final MethodHandleInvoker methodHandleInvoker = MethodHandleInvoker.of(targetClass);
            return new MethodInvokerFactory(methodHandleInvoker, methodNames, methodParamTypes);
        });

    }

    /**
     * 获取方法索引
     *
     * @param methodName 方法名
     * @param paramTypes 参数类型
     * @return 方法索引，若不存在则返回 -1
     */
    public int getMethodIndex(String methodName, Class<?>... paramTypes) {
        for (int i = 0, n = methodNames.length; i < n; i++) {
            // 优先匹配速度最快,最可能失败的情况
            if (methodNames[i].equals(methodName) && Arrays.equals(paramTypes, this.methodParamTypes[i])) {
                return i;
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 获取方法索引
     *
     * @param method 方法对象
     * @return 方法索引，若不存在则返回 -1
     */
    public int getMethodIndex(Method method) {
        return getMethodIndex(method.getName(), method.getParameterTypes());
    }

    /**
     * 获取方法索引，若不存在则抛出异常
     *
     * @param methodName 方法名
     * @param paramTypes 参数类型
     * @return 方法索引
     * @throws IllegalArgumentException 当方法不存在时抛出
     */
    public int getMethodIndexOrThrow(String methodName, Class<?>... paramTypes) {
        int methodIndex = getMethodIndex(methodName, paramTypes);
        if (methodIndex == ExceptionCode.INVALID_INDEX) {
            throw new IllegalArgumentException("Cannot find method " + methodName
                    + " with parameter types: [" + Arrays.toString(paramTypes) + "]");
        }

        return methodIndex;
    }

    @Override
    public Object invoke(int index, Object instance, Object... arguments) {
        return methodInvoker.invoke(index, instance, arguments);
    }

    @Override
    public Object invoke(int index, Object instance) {
        return methodInvoker.invoke(index, instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg) {
        return methodInvoker.invoke1(index, instance, arg);
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg1, Object arg2) {
        return methodInvoker.invoke2(index, instance, arg1, arg2);
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3) {
        return methodInvoker.invoke3(index, instance, arg1, arg2, arg3);
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4) {
        return methodInvoker.invoke4(index, instance, arg1, arg2, arg3, arg4);
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
        return methodInvoker.invoke5(index, instance, arg1, arg2, arg3, arg4, arg5);
    }

    @Override
    public int intInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.intInvoke(index, instance, arguments);
    }

    @Override
    public long longInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.longInvoke(index, instance, arguments);
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.floatInvoke(index, instance, arguments);
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.doubleInvoke(index, instance, arguments);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.booleanInvoke(index, instance, arguments);
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.byteInvoke(index, instance, arguments);
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.shortInvoke(index, instance, arguments);
    }

    @Override
    public char charInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.charInvoke(index, instance, arguments);
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg) {
        return methodInvoker.invokeInt1(index, instance, arg);
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg) {
        return methodInvoker.invokeLong1(index, instance, arg);
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg) {
        return methodInvoker.invokeFloat1(index, instance, arg);
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg) {
        return methodInvoker.invokeDouble1(index, instance, arg);
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg) {
        return methodInvoker.invokeBoolean1(index, instance, arg);
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg) {
        return methodInvoker.invokeByte1(index, instance, arg);
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg) {
        return methodInvoker.invokeShort1(index, instance, arg);
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg) {
        return methodInvoker.invokeChar1(index, instance, arg);
    }
}
