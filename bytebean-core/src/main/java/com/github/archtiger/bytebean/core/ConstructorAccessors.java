package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.List;

/**
 * 构造器访问器集合，聚合目标类的全部可访问构造器，
 * 维护参数类型 → 索引的映射并委托给底层 {@link ConstructorInvoker} 执行实例化。
 * <p>
 * 该类同时实现了 {@link ConstructorInvoker} 接口，对调用方呈现为单个高性能构造器调用器；
 * 底层优先使用字节码生成策略，生成失败时自动回退到 MethodHandle 实现。
 * <p>
 * <b>核心职责：</b>
 * <ul>
 *   <li>解析目标类的全部可访问构造器，分配统一索引空间</li>
 *   <li>维护构造器参数类型数组，支持重载精确匹配</li>
 *   <li>将实例化调用委托给单一底层 {@link ConstructorInvoker}（构造器不涉及继承链路由）</li>
 *   <li>使用 Caffeine 弱引用缓存，目标 Class 被卸载时自动清除</li>
 * </ul>
 *
 * @author ZIJIDELU
 */
public final class ConstructorAccessors implements ConstructorInvoker {

    /**
     * ConstructorAccessors 全局缓存，按目标 Class 索引。
     * 使用 Caffeine 弱引用，在目标 Class 被卸载时自动清除缓存条目。
     */
    private static final Cache<Class<?>, ConstructorAccessors> CONSTRUCTOR_ACCESSORS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 底层构造器调用器。
     * 构造器不涉及继承链路由（构造器不可继承），整个目标类共享一个 invoker；
     * 优先字节码实现，失败回退 MethodHandle。
     */
    private final ConstructorInvoker constructorInvoker;

    /**
     * 构造器参数类型数组，与 {@link #constructorInvoker} 的索引空间一一对应。
     * 下标 i 处的 Class[] 即目标类第 i 个构造器的参数类型列表，
     * 用于调用方按参数类型定位目标构造器索引。
     */
    private final Class<?>[][] constructorParameterTypes;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     *
     * @param constructorInvoker        底层构造器调用器（字节码优先，失败回退 MethodHandle）
     * @param constructorParameterTypes 构造器参数类型数组，与索引空间对齐
     */
    private ConstructorAccessors(ConstructorInvoker constructorInvoker, Class<?>[][] constructorParameterTypes) {
        this.constructorInvoker = constructorInvoker;
        this.constructorParameterTypes = constructorParameterTypes;
    }

    /**
     * 为目标类创建 ConstructorAccessors 实例（有缓存）。
     * <p>
     * 解析目标类的全部可访问构造器，分配统一索引空间；
     * 底层 invoker 优先字节码实现，生成失败时回退 MethodHandle。
     *
     * @param targetClass 目标类，不能为 null
     * @return ConstructorAccessors 实例；目标类无可访问构造器时返回 null
     */
    @Nullable
    public static ConstructorAccessors of(Class<?> targetClass) {
        return CONSTRUCTOR_ACCESSORS_CACHE.get(targetClass, k -> {
            final List<ConstructorAccessMeta> constructors = ByteBeanMemberResolver.resolveConstructors(targetClass);
            // 没有可访问构造器时无法建立索引映射，也不存在可访问的成员，直接返回 null
            if (constructors.isEmpty()) {
                return null;
            }

            final Class<?>[][] constructorParameterTypes = constructors
                    .stream()
                    .map(ConstructorAccessMeta::constructor)
                    .map(Constructor::getParameterTypes)
                    .toArray(Class[][]::new);

            // 优先使用 ByteCode 策略；生成失败时回退到 MethodHandle 策略
            final ConstructorByteCodeInvoker constructorByteCodeInvoker = ConstructorByteCodeInvoker.of(targetClass);
            if (constructorByteCodeInvoker != null) {
                return new ConstructorAccessors(constructorByteCodeInvoker, constructorParameterTypes);
            }

            final ConstructorHandleInvoker constructorHandleInvoker = ConstructorHandleInvoker.of(targetClass);

            return new ConstructorAccessors(constructorHandleInvoker, constructorParameterTypes);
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

    @Override
    public Object newInstance(int index, Object... args) {
        // 非法索引消息的改动：由误用的「字段索引」前缀改为构造器专属前缀，
        // 与字节码路径（MessagePrefixes.throwIAEForConstructor）保持一致，满足用例文档公共约定 5 的消息格式
        if (index < 0 || index >= constructorParameterTypes.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX + index);
        }

        // 获取构造器参数类型
        final Class<?>[] paramTypes = constructorParameterTypes[index];
        // 构造器参数类型为空时，调用无参构造器
        if (paramTypes.length == 0) {
            return constructorInvoker.newInstance();
        }

        return constructorInvoker.newInstance(index, args);
    }

    @Override
    public Object newInstance() {
        return constructorInvoker.newInstance();
    }
}
