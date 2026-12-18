package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.internal.bytecode.constructor.ConstructorByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Optional;

/**
 * 基于字节码生成实现的构造器访问器，通过 {@link ConstructorByteCodeInvokerGenerator} 获取生成类并委托。
 * 两种模式各持一份缓存：{@link #of(Class)} 为 NESTMATE 模式，{@link #ofPublic(Class)} 为只调用
 * public 构造器的 public 模式。生成失败时两者均返回 null，上层应回退到 MethodHandle 路径。
 * <p>
 * 参数数量校验在本类完成：构造时按与生成器同源的构造器列表建立参数个数表，委托前校验索引与实参个数；
 * 生成方法只保留分派与构造调用，避免每个带参分支内联校验与全类异常工厂的体积开销。
 * 异常类型与消息与 MethodHandle 路径同源，索引边界校验先于数量校验。
 */
public final class ConstructorByteCodeInvoker implements RawConstructorInvoker {

    /**
     * 访问器实例缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收；失败以空 Optional 缓存。
     */
    private static final Cache<Class<?>, Optional<ConstructorByteCodeInvoker>> INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * public 模式实例缓存，与 NESTMATE 模式分开缓存，避免同一 Class 的两种模式互相顶替。
     */
    private static final Cache<Class<?>, Optional<ConstructorByteCodeInvoker>> PUBLIC_INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private final RawConstructorInvoker constructorInvoker;

    /**
     * 局部索引 → 该构造器的参数个数，与生成类 tableswitch 下标同源
     */
    private final int[] parameterCounts;

    private ConstructorByteCodeInvoker(RawConstructorInvoker constructorInvoker, int[] parameterCounts) {
        this.constructorInvoker = constructorInvoker;
        this.parameterCounts = parameterCounts;
    }

    /**
     * 返回目标类的构造器访问器，缓存有效期内同一 Class 复用同一实例。
     *
     * @param targetClass 声明类
     * @return 构造器访问器；无法生成时为 null
     */
    @Nullable
    public static ConstructorByteCodeInvoker of(Class<?> targetClass) {
        return INVOKER_CACHE.get(targetClass, ConstructorByteCodeInvoker::create).orElse(null);
    }

    /**
     * 返回目标类 public 模式的构造器访问器，只调用 public 构造器。
     *
     * @param targetClass 声明类
     * @return 访问器；无可调用构造器或生成失败时为 null
     */
    @Nullable
    public static ConstructorByteCodeInvoker ofPublic(Class<?> targetClass) {
        return PUBLIC_INVOKER_CACHE.get(targetClass, ConstructorByteCodeInvoker::createPublic).orElse(null);
    }

    /**
     * 生成并实例化目标类的构造器访问器。
     *
     * @param targetClass 声明类
     * @return 访问器；生成失败时为空 `Optional`
     */
    private static Optional<ConstructorByteCodeInvoker> create(Class<?> targetClass) {
        return instantiate(ConstructorByteCodeInvokerGenerator.generateClass(targetClass),
                ByteBeanMemberResolver.resolveConstructors(targetClass));
    }

    /**
     * 生成并实例化目标类 public 模式的构造器访问器。
     *
     * @param targetClass 声明类
     * @return 访问器；生成失败时为空 `Optional`
     */
    private static Optional<ConstructorByteCodeInvoker> createPublic(Class<?> targetClass) {
        return instantiate(ConstructorByteCodeInvokerGenerator.generatePublicClass(targetClass),
                ConstructorByteCodeInvokerGenerator.usableConstructors(targetClass));
    }

    private static Optional<ConstructorByteCodeInvoker> instantiate(
            Optional<Class<? extends RawConstructorInvoker>> generateResult,
            List<ConstructorAccessMeta> constructors) {
        if (generateResult.isEmpty()) {
            return Optional.empty();
        }

        try {
            final RawConstructorInvoker constructorInvoker =
                    generateResult.get().getDeclaredConstructor().newInstance();
            // 与生成器同源：参数个数表按下标即 tableswitch 索引
            final int[] parameterCounts = new int[constructors.size()];
            for (int i = 0; i < parameterCounts.length; i++) {
                parameterCounts[i] = constructors.get(i).constructor().getParameterCount();
            }
            return Optional.of(new ConstructorByteCodeInvoker(constructorInvoker, parameterCounts));
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public Object newInstance(int index, Object... args) {
        if (index < 0 || index >= parameterCounts.length) {
            throw invalidConstructorIndex(index);
        }
        final int expected = parameterCounts[index];
        // 无参构造器不读取 args：多传参数与 args == null 均被忽略（C-INV-05、EB-014）
        if (expected > 0 && args.length != expected) {
            throw wrongArgumentCount(args.length, expected);
        }
        return constructorInvoker.newInstance(index, args);
    }

    @Override
    public Object newInstance() {
        return constructorInvoker.newInstance();
    }

    // 异常构造走冷路径，保持 newInstance 热路径体积稳定可内联
    private static IllegalArgumentException invalidConstructorIndex(int index) {
        return new IllegalArgumentException(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX + index);
    }

    private static IllegalArgumentException wrongArgumentCount(int actualCount, int expectedCount) {
        return new IllegalArgumentException(MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX + actualCount
                + MessagePrefixes.ARG_COUNT_EXPECTED_INFIX + expectedCount);
    }
}
