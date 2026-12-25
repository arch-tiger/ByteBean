package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 基于 MethodHandle 的构造器调用器。
 * 当字节码生成不可行时，作为回退策略使用。访问模式（privateLookupIn vs publicLookup）
 * 由 {@link AccessCapability} 一次性探测并固化，每个类自始至终只走一种模式。
 * 使用 asSpreader 支持可变参数调用，并缓存无参构造器句柄供 {@code newInstance()} 直接调用。
 * <p>
 * 构造器自身抛出的异常（运行时、受检、{@link Error}）均原样透出，经 sneaky-throw 助手抛出，不产生包装层。
 */
public final class ConstructorHandleInvoker implements ConstructorInvoker {

    /**
     * 缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收；失败以空 Optional 缓存。
     */
    private static final Cache<Class<?>, Optional<ConstructorHandleInvoker>> CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private final MethodHandle[] constructorHandles;

    /**
     * 无参构造器句柄；目标类未声明无参构造器时为 {@code null}
     */
    private final MethodHandle noArgConstructorHandle;

    /**
     * 目标类全限定名，用于无参构造器缺失时的异常消息
     */
    private final String targetClassName;

    private ConstructorHandleInvoker(MethodHandle[] constructorHandles,
                                     MethodHandle noArgConstructorHandle,
                                     String targetClassName) {
        this.constructorHandles = constructorHandles;
        this.noArgConstructorHandle = noArgConstructorHandle;
        this.targetClassName = targetClassName;
    }

    /**
     * 返回目标类构造器调用器，缓存有效期内同一 Class 复用同一实例。
     * 访问模式由 {@link AccessCapability#levelOf(Class)} 判定：PRIVATE 走 privateLookupIn，
     * PUBLIC_ONLY 走 publicLookup 且只保留 public 构造器。构建失败时返回空 Optional。
     *
     * @param targetClass 目标类
     * @return ConstructorHandleInvoker 实例；构建失败为空 {@link Optional}
     * @throws NullPointerException targetClass 为 null
     */
    public static Optional<ConstructorHandleInvoker> of(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return CACHE.get(targetClass, ConstructorHandleInvoker::create);
    }

    /**
     * 解析构造器并构建访问器实例；访问模式由目标类的 {@link AccessCapability.Level} 决定。
     * 构建失败（如无构造器可访问、反射失败）时返回空 Optional 并被缓存，避免重复尝试。
     *
     * @param targetClass 目标类
     * @return ConstructorHandleInvoker 实例；构建失败为空 {@link Optional}
     */
    private static Optional<ConstructorHandleInvoker> create(Class<?> targetClass) {
        final boolean publicOnly =
                AccessCapability.levelOf(targetClass) == AccessCapability.Level.PUBLIC_ONLY;
        final List<ConstructorAccessMeta> constructors = ByteBeanMemberResolver.resolveConstructors(targetClass)
                .stream()
                .filter(meta -> !publicOnly || AccessCapability.isUsable(meta.constructor()))
                .toList();

        final MethodHandle[] constructorHandles = new MethodHandle[constructors.size()];
        MethodHandle noArgConstructorHandle = null;
        try {
            final MethodHandles.Lookup lookup = publicOnly
                    ? MethodHandles.publicLookup()
                    : MethodHandles.privateLookupIn(targetClass, LOOKUP);
            for (int i = 0; i < constructors.size(); i++) {
                Constructor<?> constructor = constructors.get(i).constructor();
                MethodHandle handle = lookup.unreflectConstructor(constructor);
                if (constructor.isVarArgs()) {
                    handle = handle.asFixedArity();
                }
                // 统一走 asSpreader：无参构造器用 asSpreader(0)，使 invoke(args) 路径兼容空数组与多传参数校验
                MethodHandle spreader = handle.asSpreader(Object[].class, constructor.getParameterCount());
                constructorHandles[i] = spreader;
                if (constructor.getParameterCount() == 0) {
                    // noArg 句柄保留原始 () 签名，asType 成 ()Object，供 newInstance() 直接 invokeExact
                    noArgConstructorHandle = handle.asType(MethodType.methodType(Object.class));
                }
            }
        } catch (IllegalAccessException e) {
            return Optional.empty();
        }

        return Optional.of(new ConstructorHandleInvoker(constructorHandles, noArgConstructorHandle,
                targetClass.getName()));
    }

    @Override
    public Object newInstance(int index, Object... args) {
        if (index < 0 || index >= constructorHandles.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX + index);
        }

        // 无参构造器不短路：asSpreader/无参句柄自行校验参数个数，多传参数由 JDK 自然抛错。
        try {
            return constructorHandles[index].invoke(args);
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    @Override
    public Object newInstance() {
        if (noArgConstructorHandle == null) {
            throw new IllegalArgumentException(MessagePrefixes.NO_NO_ARG_CONSTRUCTOR_PREFIX + targetClassName);
        }
        try {
            return noArgConstructorHandle.invokeExact();
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    /**
     * 以不声明 throws 的方式原样抛出受检异常，使句柄路径与字节码路径的异常口径一致。
     * 泛型擦除让调用点按未受检异常处理；运行时抛出的仍是原异常实例。
     *
     * @param throwable 目标构造器抛出的异常
     * @param <T>       异常类型
     * @return 仅为让调用点可抛而声明，实际不会返回
     * @throws T 原异常
     */
    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneakyThrow(Throwable throwable) throws T {
        throw (T) throwable;
    }

}
