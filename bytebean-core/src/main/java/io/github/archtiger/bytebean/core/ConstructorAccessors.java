package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Constructor;
import java.util.*;

/**
 * 构造器访问器集合，聚合目标类的全部可访问构造器，
 * 维护构造器对象 → 索引的映射并委托给底层 {@link ConstructorInvoker} 执行实例化。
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
     * 反射构造器对象到索引的精确映射，键为 Constructor.equals 语义。
     */
    private final Map<Constructor<?>, Integer> constructorIndexes;

    /**
     * 无参构造器的统一索引；目标类不存在无参构造器时为 {@link ExceptionCode#INVALID_INDEX}（-1）。
     */
    private final int noArgIndex;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     *
     * @param constructorInvoker 底层构造器调用器
     * @param constructorIndexes 反射构造器对象到索引的映射
     * @param noArgIndex         无参构造器索引，不存在时为 -1
     */
    private ConstructorAccessors(ConstructorInvoker constructorInvoker,
                                 Map<Constructor<?>, Integer> constructorIndexes,
                                 int noArgIndex) {
        this.constructorInvoker = constructorInvoker;
        this.constructorIndexes = constructorIndexes;
        this.noArgIndex = noArgIndex;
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

            final Map<Constructor<?>, Integer> constructorIndexes = new LinkedHashMap<>(constructors.size());
            int noArgIndex = ExceptionCode.INVALID_INDEX;
            for (int i = 0; i < constructors.size(); i++) {
                final Constructor<?> constructor = constructors.get(i).constructor();
                if (constructor.getParameterCount() == 0) {
                    noArgIndex = i;
                }
                constructorIndexes.put(constructor, i);
            }
            final Map<Constructor<?>, Integer> indexes = Collections.unmodifiableMap(constructorIndexes);

            final ConstructorByteCodeInvoker constructorByteCodeInvoker = ConstructorByteCodeInvoker.of(targetClass);
            if (constructorByteCodeInvoker != null) {
                return Holder.of(new ConstructorAccessors(constructorByteCodeInvoker, indexes, noArgIndex));
            }

            try {
                final ConstructorHandleInvoker constructorHandleInvoker = ConstructorHandleInvoker.of(targetClass);
                return Holder.of(new ConstructorAccessors(constructorHandleInvoker, indexes, noArgIndex));
            } catch (RuntimeException e) {
                // 句柄路径最终无法取得访问权时按 README 返回空 Holder，不泄漏访问异常。
                return Holder.empty();
            }
        });
    }

    /**
     * 获取构造器索引
     *
     * @param paramTypes 构造器参数类型，非 null
     * @return 构造器索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException paramTypes 为 null
     */
    public int indexOfParams(Class<?>... paramTypes) {
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");

        for (Map.Entry<Constructor<?>, Integer> entry : constructorIndexes.entrySet()) {
            if (Arrays.equals(paramTypes, entry.getKey().getParameterTypes())) {
                return entry.getValue();
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按反射构造器对象（Constructor.equals）精确匹配统一索引。
     *
     * @param constructor 构造器对象，非 null
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException constructor 为 null
     */
    public int indexOfConstructor(Constructor<?> constructor) {
        Objects.requireNonNull(constructor, "constructor must not be null");
        final Integer index = constructorIndexes.get(constructor);
        return index == null ? ExceptionCode.INVALID_INDEX : index;
    }

    @Override
    public Object newInstance(int index, Object... args) {
        if (noArgIndex >= 0 && index == noArgIndex) {
            return constructorInvoker.newInstance();
        }
        if (index < 0 || index >= constructorIndexes.size()) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX + index);
        }

        return constructorInvoker.newInstance(index, args);
    }

    @Override
    public Object newInstance() {
        return constructorInvoker.newInstance();
    }
}
