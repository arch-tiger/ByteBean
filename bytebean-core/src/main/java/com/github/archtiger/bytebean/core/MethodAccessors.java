package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import com.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.core.support.model.MethodGroup;
import com.github.archtiger.bytebean.core.support.model.MethodIdentify;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * 方法访问器集合，聚合目标类及其父类的全部可访问方法，
 * 维护方法名+参数类型 → 索引的映射并委托给底层 {@link MethodInvoker} 执行调用。
 * <p>
 * 该类同时实现了 {@link MethodInvoker} 接口，对调用方呈现为单个高性能方法调用器；
 * 底层优先使用字节码生成策略，生成失败时自动回退到 MethodHandle 实现。
 * <p>
 * <b>核心职责：</b>
 * <ul>
 *   <li>通过 {@link MethodGroup} 拉平继承链上的全部可访问方法，分配统一索引空间</li>
 *   <li>维护 methodNames / methodParamTypes 并行数组，支持重载精确匹配</li>
 *   <li>将方法调用委托给单一底层 {@link MethodInvoker}（方法解析时已由 MethodGroup 统一处理继承链）</li>
 *   <li>使用 Caffeine 弱引用缓存，目标 Class 被卸载时自动清除</li>
 * </ul>
 *
 * @author ZIJIDELU
 */
public final class MethodAccessors implements MethodInvoker {

    /**
     * MethodAccessors 全局缓存，按目标 Class 索引。
     * 使用 Caffeine 弱引用，在目标 Class 被卸载时自动清除缓存条目。
     */
    private static final Cache<Class<?>, MethodAccessors> METHOD_ACCESSORS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 底层方法调用器。
     * 方法解析时已由 {@link MethodGroup} 统一处理继承链，整个目标类共享一个 invoker；
     * 优先字节码实现，失败回退 MethodHandle。
     */
    private final MethodInvoker methodInvoker;

    /**
     * 方法名称数组，与 methodParamTypes / methodInvoker 的索引空间对齐。
     * 下标 i 处的字符串即目标类第 i 个方法名，
     * 与 {@link #methodParamTypes}[i] 配合唯一标识一个方法。
     */
    private final String[] methodNames;

    /**
     * 方法参数类型数组，与 methodNames / methodInvoker 的索引空间对齐。
     * 每个元素是一个 Class[]，表示对应索引方法的参数类型列表，
     * 与 {@link #methodNames}[i] 配合唯一标识一个重载方法。
     */
    private final Class<?>[][] methodParamTypes;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     * 三份并行数组的下标必须严格对齐：methodInvoker / methodNames / methodParamTypes 指向同一个方法。
     *
     * @param methodInvoker   底层方法调用器（字节码优先，失败回退 MethodHandle）
     * @param methodNames     方法名称数组，按统一索引空间排列
     * @param methodParamTypes 方法参数类型数组，与 methodNames 一一对应
     */
    private MethodAccessors(MethodInvoker methodInvoker,
                            String[] methodNames,
                            Class<?>[][] methodParamTypes
    ) {
        this.methodNames = methodNames;
        this.methodParamTypes = methodParamTypes;
        this.methodInvoker = methodInvoker;
    }

    /**
     * 为目标类创建 MethodAccessors 实例（有缓存）。
     * <p>
     * 通过 {@link MethodGroup} 拉平目标类继承链上的全部可访问方法，分配统一索引空间；
     * 底层 invoker 优先字节码实现，生成失败时回退 MethodHandle。
     *
     * @param targetClass 目标类，不能为 null
     * @return MethodAccessors 实例；目标类无可访问方法时返回 null
     */
    @Nullable
    public static MethodAccessors of(Class<?> targetClass) {
        return METHOD_ACCESSORS_CACHE.get(targetClass, k -> {
            final MethodGroup methodGroup = MethodGroup.of(targetClass);
            // 没有可访问方法时无法建立索引映射，也不存在可访问的成员，直接返回 null
            if (!methodGroup.ok()) {
                return null;
            }

            final String[] methodNames = new String[methodGroup.methodAllList().size()];
            final Class<?>[][] methodParamTypes = new Class<?>[methodGroup.methodAllList().size()][];
            for (int i = 0; i < methodGroup.methodAllList().size(); i++) {
                MethodIdentify methodIdentify = methodGroup.methodAllList().get(i);
                // 统一通过 access() 取得访问元数据，再读取底层反射方法。
                Method method = methodIdentify.access().method();
                methodNames[i] = method.getName();
                methodParamTypes[i] = method.getParameterTypes();
            }

            // 优先使用 ByteCode 策略；生成失败时回退到 MethodHandle 策略
            final MethodByteCodeInvoker methodByteCodeInvoker = MethodByteCodeInvoker.of(targetClass);
            if (methodByteCodeInvoker != null) {
                return new MethodAccessors(methodByteCodeInvoker, methodNames, methodParamTypes);
            }

            // 使用 MethodHandleInvoker 实现类
            final MethodHandleInvoker methodHandleInvoker = MethodHandleInvoker.of(targetClass);
            return new MethodAccessors(methodHandleInvoker, methodNames, methodParamTypes);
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
