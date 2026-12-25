package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 基于 MethodHandle 的构造器调用器。
 * 当构造器数量过多导致字节码生成不可行时，作为回退策略使用。
 * 使用 asSpreader 支持可变参数调用，并缓存无参构造器句柄供 {@code newInstance()} 直接调用。
 * <p>
 * 异常口径与字节码路径一致：构造器自身抛出的运行时异常、{@link Error} 与受检异常均原样透出，
 * 受检异常经 sneaky-throw 助手抛出，不产生包装层。
 */
public final class ConstructorHandleInvoker implements ConstructorInvoker {

    /**
     * 私有视图缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收。
     */
    private static final Cache<Class<?>, ConstructorHandleInvoker> PRIVATE_INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 公开视图缓存，与私有视图分开缓存，避免同一 Class 的两种视图互相顶替。
     */
    private static final Cache<Class<?>, ConstructorHandleInvoker> PUBLIC_INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private final MethodHandle[] constructorHandles;

    private final Class<?>[][] constructorParameterTypes;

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
                                     Class<?>[][] constructorParameterTypes,
                                     String targetClassName) {
        this.constructorHandles = constructorHandles;
        this.noArgConstructorHandle = noArgConstructorHandle;
        this.constructorParameterTypes = constructorParameterTypes;
        this.targetClassName = targetClassName;
    }

    /**
     * 返回目标类的私有视图构造器调用器，缓存有效期内同一 Class 复用同一实例。
     *
     * @param targetClass 目标类
     * @return ConstructorHandleInvoker 实例
     */
    public static ConstructorHandleInvoker of(Class<?> targetClass) {
        return PRIVATE_INVOKER_CACHE.get(targetClass, type -> create(type, false));
    }

    /**
     * 返回目标类的私有视图构造器调用器；构建失败时返回 null，供上层按失败处理。
     *
     * @param targetClass 目标类
     * @return ConstructorHandleInvoker 实例；构建失败为 null
     */
    @Nullable
    public static ConstructorHandleInvoker tryOf(Class<?> targetClass) {
        return tryOf(targetClass, false);
    }

    /**
     * 返回目标类构造器调用器；构建失败时返回 null，供上层按失败处理。
     *
     * @param targetClass 目标类
     * @param publicOnly  为 true 时使用 publicLookup 且只保留 public 构造器
     * @return ConstructorHandleInvoker 实例；构建失败为 null
     */
    @Nullable
    public static ConstructorHandleInvoker tryOf(Class<?> targetClass, boolean publicOnly) {
        final Cache<Class<?>, ConstructorHandleInvoker> cache =
                publicOnly ? PUBLIC_INVOKER_CACHE : PRIVATE_INVOKER_CACHE;
        try {
            return cache.get(targetClass, type -> create(type, publicOnly));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * 解析构造器并构建访问器实例。
     *
     * @param targetClass 目标类
     * @param publicOnly  为 true 时使用 publicLookup 且只保留 public 构造器
     * @return ConstructorHandleInvoker 实例
     */
    private static ConstructorHandleInvoker create(Class<?> targetClass, boolean publicOnly) {
        final List<ConstructorAccessMeta> constructors = ByteBeanMemberResolver.resolveConstructors(targetClass)
                .stream()
                .filter(meta -> !publicOnly || AccessCapability.isUsable(meta.constructor()))
                .toList();

        final Class<?>[][] constructorParameterTypes = constructors
                .stream()
                .map(ConstructorAccessMeta::constructor)
                .map(Constructor::getParameterTypes)
                .toArray(Class[][]::new);

        final MethodHandle[] constructorHandles = new MethodHandle[constructors.size()];
        MethodHandle noArgConstructorHandle = null;
        try {
            final MethodHandles.Lookup lookup = publicOnly
                    ? MethodHandles.publicLookup()
                    : MethodHandles.privateLookupIn(targetClass, LOOKUP);
            for (int i = 0; i < constructors.size(); i++) {
                Constructor<?> constructor = constructors.get(i).constructor();
                if (constructor.getParameterCount() == 0) {
                    MethodHandle handle = lookup.unreflectConstructor(constructor)
                            .asType(MethodType.methodType(Object.class));
                    constructorHandles[i] = handle;
                    noArgConstructorHandle = handle;
                } else {
                    MethodHandle handle = lookup.unreflectConstructor(constructor);
                    if (constructor.isVarArgs()) {
                        handle = handle.asFixedArity();
                    }
                    constructorHandles[i] = handle.asSpreader(Object[].class, constructor.getParameterCount());
                }
            }
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }

        return new ConstructorHandleInvoker(constructorHandles, noArgConstructorHandle,
                constructorParameterTypes, targetClass.getName());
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

        // 数量校验与字节码路径同序：先按无参跳过，再读 args.length，args == null 自然抛 NullPointerException（D6）。
        if (args.length != paramTypes.length) {
            throw wrongArgumentCount(args.length, paramTypes.length);
        }
        try {
            return constructorHandles[index].invoke(args);
        } catch (RuntimeException | Error e) {
            // 运行时异常与 Error 原样透出，与字节码路径的 checkcast / 拆箱行为一致（INV-03）。
            throw e;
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
        } catch (RuntimeException | Error e) {
            // 零参入口与带参入口同口径：不包装运行时异常与 Error。
            throw e;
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

    private static IllegalArgumentException wrongArgumentCount(int actualCount, int expectedCount) {
        return new IllegalArgumentException(MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX + actualCount
                + MessagePrefixes.ARG_COUNT_EXPECTED_INFIX + expectedCount);
    }

}
