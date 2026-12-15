package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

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
 * 异常口径与字节码路径一致：{@link RuntimeException} 与 {@link Error} 原样透出，仅受检异常包装为
 * {@link RuntimeException}（构造器不能声明受检异常，该分支实际不可达）。
 */
public final class ConstructorHandleInvoker implements ConstructorInvoker {

    /**
     * 访问器实例缓存，按目标 Class 索引。Caffeine 弱键弱值，Class 卸载时自动清除。
     */
    private static final Cache<Class<?>, ConstructorHandleInvoker> INVOKER_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private final MethodHandle[] constructorHandles;

    private final Class<?>[][] constructorParameterTypes;

    /** 无参构造器句柄；目标类未声明无参构造器时为 {@code null} */
    private final MethodHandle noArgConstructorHandle;

    /** 目标类全限定名，用于无参构造器缺失时的异常消息 */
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
     * 返回目标类的构造器访问器，缓存有效期内同一 Class 复用同一实例。
     *
     * @param targetClass 目标类
     * @return ConstructorHandleInvoker 实例
     */
    public static ConstructorHandleInvoker of(Class<?> targetClass) {
        return INVOKER_CACHE.get(targetClass, ConstructorHandleInvoker::create);
    }

    /**
     * 解析构造器并构建访问器实例。
     *
     * @param targetClass 目标类
     * @return ConstructorHandleInvoker 实例
     */
    private static ConstructorHandleInvoker create(Class<?> targetClass) {
        final List<ConstructorAccessMeta> constructors = ByteBeanMemberResolver.resolveConstructors(targetClass);

        final Class<?>[][] constructorParameterTypes = constructors
                .stream()
                .map(ConstructorAccessMeta::constructor)
                .map(Constructor::getParameterTypes)
                .toArray(Class[][]::new);

        final MethodHandle[] constructorHandles = new MethodHandle[constructors.size()];
        MethodHandle noArgConstructorHandle = null;
        try {
            final MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            for (int i = 0; i < constructors.size(); i++) {
                Constructor<?> constructor = constructors.get(i).constructor();
                if (constructor.getParameterCount() == 0) {
                    MethodHandle handle = privateLookup.unreflectConstructor(constructor)
                            .asType(MethodType.methodType(Object.class));
                    constructorHandles[i] = handle;
                    noArgConstructorHandle = handle;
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

        // asSpreader 的参数数量检查抛 IllegalArgumentException，先显式校验，避免与构造器自身异常混淆。
        if (args == null || args.length != paramTypes.length) {
            throw wrongArgumentCount(args == null ? 0 : args.length, paramTypes.length);
        }
        try {
            return constructorHandles[index].invoke(args);
        } catch (RuntimeException | Error e) {
            // 运行时异常与 Error 原样透出，与字节码路径的 checkcast / 拆箱行为一致（INV-03）。
            throw e;
        } catch (Throwable e) {
            // 构造器不能声明受检异常；此分支仅闭合编译，保留统一包装以免变体未来泄漏受检异常。
            throw new RuntimeException(e);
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
            throw new RuntimeException(e);
        }
    }

    private static IllegalArgumentException wrongArgumentCount(int actualCount, int expectedCount) {
        return new IllegalArgumentException(MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX + actualCount
                + MessagePrefixes.ARG_COUNT_EXPECTED_INFIX + expectedCount);
    }

}
