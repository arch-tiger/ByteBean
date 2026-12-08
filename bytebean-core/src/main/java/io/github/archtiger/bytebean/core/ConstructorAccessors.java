package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import com.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 构造器访问器集合，聚合目标类的全部可访问构造器，
 * 维护参数类型 → 索引的映射并委托给底层 {@link ConstructorInvoker} 执行实例化。
 * <p>
 * 构造器不涉及继承链路由，整个目标类共享一个底层 invoker；
 * 优先字节码生成策略，失败时自动回退 MethodHandle。
 * 使用 Caffeine 弱引用缓存，目标 Class 被卸载时自动清除。
 *
 * @author ZIJIDELU
 */
public final class ConstructorAccessors implements ConstructorInvoker {

    /**
     * 全局缓存，按目标 Class 索引。Caffeine 弱引用，目标 Class 卸载时自动清除。
     */
    private static final Cache<Class<?>, Holder<ConstructorAccessors>> CONSTRUCTOR_ACCESSORS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 底层构造器调用器，优先字节码实现，失败回退 MethodHandle。
     */
    private final ConstructorInvoker constructorInvoker;

    /**
     * 构造器参数类型数组，与 {@link #constructorInvoker} 的索引空间一一对应。
     */
    private final Class<?>[][] constructorParameterTypes;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     *
     * @param constructorInvoker        底层构造器调用器
     * @param constructorParameterTypes 构造器参数类型数组
     */
    private ConstructorAccessors(ConstructorInvoker constructorInvoker, Class<?>[][] constructorParameterTypes) {
        this.constructorInvoker = constructorInvoker;
        this.constructorParameterTypes = constructorParameterTypes;
    }

    /**
     * 为目标类创建 ConstructorAccessors 实例（有缓存）。
     *
     * @param targetClass 目标类，不能为 null
     * @return ConstructorAccessors 实例；目标类无可访问构造器时返回空 Holder（Holder.empty()）
     */
    public static Holder<ConstructorAccessors> of(Class<?> targetClass) {
        return CONSTRUCTOR_ACCESSORS_CACHE.get(targetClass, k -> {
            final List<ConstructorAccessMeta> constructors = ByteBeanMemberResolver.resolveConstructors(targetClass);
            if (constructors.isEmpty()) {
                return Holder.empty();
            }

            final Class<?>[][] constructorParameterTypes = constructors
                    .stream()
                    .map(ConstructorAccessMeta::constructor)
                    .map(Constructor::getParameterTypes)
                    .toArray(Class[][]::new);

            final ConstructorByteCodeInvoker constructorByteCodeInvoker = ConstructorByteCodeInvoker.of(targetClass);
            if (constructorByteCodeInvoker != null) {
                return Holder.of(new ConstructorAccessors(constructorByteCodeInvoker, constructorParameterTypes));
            }

            final ConstructorHandleInvoker constructorHandleInvoker = ConstructorHandleInvoker.of(targetClass);
            return Holder.of(new ConstructorAccessors(constructorHandleInvoker, constructorParameterTypes));
        });
    }

    /**
     * 获取构造器索引
     *
     * @param paramTypes 构造器参数类型，非 null
     * @return 构造器索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException paramTypes 为 null
     */
    public int getConstructorIndex(Class<?>... paramTypes) {
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");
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
     * @param constructor 构造器对象，非 null
     * @return 构造器索引，若不存在则返回 -1
     * @throws NullPointerException constructor 为 null
     */
    public int getConstructorIndex(Constructor<?> constructor) {
        Objects.requireNonNull(constructor, "constructor must not be null");
        return getConstructorIndex(constructor.getParameterTypes());
    }

    @Override
    public Object newInstance(int index, Object... args) {
        if (index < 0 || index >= constructorParameterTypes.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX + index);
        }

        final Class<?>[] paramTypes = constructorParameterTypes[index];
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
