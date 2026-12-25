package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.ReflectUtil;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 基于 MethodHandle 的方法调用器。
 * 当字节码生成不可行时，作为回退策略使用。访问模式（privateLookupIn vs publicLookup）
 * 由 {@link AccessCapability} 一次性探测并固化，每个类自始至终只走一种模式。
 * 所有句柄适配为通用 (Object, Object...)Object 签名，便于 invokeExact 在固定参数分支上直接调用。
 */
public final class MethodHandleInvoker implements MethodInvoker {

    /**
     * 缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收；失败以空 Optional 缓存。
     */
    private static final Cache<Class<?>, Optional<MethodHandleInvoker>> CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private final MethodHandle[] methodHandles;

    private MethodHandleInvoker(MethodHandle[] methodHandles) {
        this.methodHandles = methodHandles;
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= methodHandles.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
        }
    }

    /**
     * 返回目标类方法调用器，缓存有效期内同一 Class 复用同一实例。
     * 访问模式由 {@link AccessCapability#levelOf(Class)} 判定：PRIVATE 走 privateLookupIn，
     * PUBLIC_ONLY 走 publicLookup 且只保留 public 方法。构建失败时返回空 Optional。
     *
     * @param targetClass 声明类
     * @return MethodHandleInvoker 实例；构建失败为空 {@link Optional}
     * @throws NullPointerException targetClass 为 null
     */
    public static Optional<MethodHandleInvoker> of(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");
        return CACHE.get(targetClass, MethodHandleInvoker::create);
    }

    /**
     * 解析方法并构建访问器实例；访问模式由目标类的 {@link AccessCapability.Level} 决定。
     * 构建失败（如无方法可调用、反射失败）时返回空 Optional 并被缓存，避免重复尝试。
     *
     * @param targetClass 声明类
     * @return MethodHandleInvoker 实例；构建失败为空 {@link Optional}
     */
    private static Optional<MethodHandleInvoker> create(Class<?> targetClass) {
        final boolean publicOnly =
                AccessCapability.levelOf(targetClass) == AccessCapability.Level.PUBLIC_ONLY;
        try {
            final MethodGroup methodGroup = MethodGroup.localOf(targetClass);
            final MethodHandles.Lookup lookup = publicOnly
                    ? MethodHandles.publicLookup()
                    : MethodHandles.privateLookupIn(targetClass, LOOKUP);
            final List<Method> methods = publicOnly
                    ? methodGroup.methodAllList().stream()
                    .map(identify -> identify.access().method())
                    .filter(AccessCapability::isUsable)
                    .toList()
                    : methodGroup.methodAllList().stream()
                    .map(identify -> identify.access().method())
                    .toList();
            final int size = methods.size();
            final MethodHandle[] methodHandles = new MethodHandle[size];

            for (int i = 0; i < size; i++) {
                final Method method = methods.get(i);
                final MethodHandle methodHandle = lookup.unreflect(method);
                final MethodType genericType = MethodType.genericMethodType(method.getParameterCount() + 1);
                methodHandles[i] = methodHandle.asType(genericType);
            }

            return Optional.of(new MethodHandleInvoker(methodHandles));
        } catch (IllegalAccessException e) {
            return Optional.empty();
        }
    }

    /**
     * 以不声明 throws 的方式原样抛出受检异常，使句柄路径与字节码路径的异常口径一致。
     * 泛型擦除让调用点按未受检异常处理；运行时抛出的仍是原异常实例。
     *
     * @param throwable 目标方法抛出的异常
     * @param <T>       异常类型
     * @return 仅为让调用点可抛而声明，实际不会返回
     * @throws T 原异常
     */
    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneakyThrow(Throwable throwable) throws T {
        throw (T) throwable;
    }

    private Object call(int index, Object instance, Object... arguments) {
        checkIndex(index);
        return callUnchecked(index, instance, arguments);
    }

    // 调用方已完成索引校验；基本类型返回值入口复用本方法，避免重复 checkIndex
    private Object callUnchecked(int index, Object instance, Object... arguments) {
        // 接口约定 null 参数数组表示无参方法，先归一为空数组，避免读取 length 时 NPE。
        final Object[] actualArguments = arguments == null ? ReflectUtil.EMPTY_PARAMS : arguments;
        try {
            return switch (actualArguments.length) {
                case 0 -> methodHandles[index].invokeExact(instance);
                case 1 -> methodHandles[index].invokeExact(instance, actualArguments[0]);
                case 2 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1]);
                case 3 ->
                        methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2]);
                case 4 ->
                        methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3]);
                case 5 ->
                        methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4]);
                case 6 ->
                        methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5]);
                case 7 ->
                        methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5], actualArguments[6]);
                case 8 ->
                        methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5], actualArguments[6], actualArguments[7]);
                case 9 ->
                        methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5], actualArguments[6], actualArguments[7], actualArguments[8]);
                case 10 ->
                        methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5], actualArguments[6], actualArguments[7], actualArguments[8], actualArguments[9]);
                default -> {
                    // invokeWithArguments 只展开一层数组，接收者与实参必须放在同一个扁平数组中。
                    // 若写成 (instance, arguments)，整个 arguments 会被当作第二个实参，实参数量与句柄类型不符。
                    Object[] allArguments = new Object[actualArguments.length + 1];
                    allArguments[0] = instance;
                    System.arraycopy(actualArguments, 0, allArguments, 1, actualArguments.length);
                    yield methodHandles[index].invokeWithArguments(allArguments);
                }
            };
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    // 固定参数入口直接 invokeExact，不经过 Object... 数组，避免每次调用分配参数数组。
    private Object call0(int index, Object instance) {
        checkIndex(index);
        try {
            return methodHandles[index].invokeExact(instance);
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    private Object call1(int index, Object instance, Object arg1) {
        checkIndex(index);
        try {
            return methodHandles[index].invokeExact(instance, arg1);
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    @Override
    public Object invoke(int index, Object instance, Object... arguments) {
        return call(index, instance, arguments);
    }

    @Override
    public Object invoke0(int index, Object instance) {
        return call0(index, instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg) {
        return call1(index, instance, arg);
    }

    @Override
    public int intInvoke(int index, Object instance, Object... arguments) {
        checkIndex(index);
        return (int) callUnchecked(index, instance, arguments);
    }

    @Override
    public long longInvoke(int index, Object instance, Object... arguments) {
        checkIndex(index);
        return (long) callUnchecked(index, instance, arguments);
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... arguments) {
        checkIndex(index);
        return (float) callUnchecked(index, instance, arguments);
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... arguments) {
        checkIndex(index);
        return (double) callUnchecked(index, instance, arguments);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... arguments) {
        checkIndex(index);
        return (boolean) callUnchecked(index, instance, arguments);
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... arguments) {
        checkIndex(index);
        return (byte) callUnchecked(index, instance, arguments);
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... arguments) {
        checkIndex(index);
        return (short) callUnchecked(index, instance, arguments);
    }

    @Override
    public char charInvoke(int index, Object instance, Object... arguments) {
        checkIndex(index);
        return (char) callUnchecked(index, instance, arguments);
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg) {
        return call1(index, instance, arg);
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg) {
        return call1(index, instance, arg);
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg) {
        return call1(index, instance, arg);
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg) {
        return call1(index, instance, arg);
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg) {
        return call1(index, instance, arg);
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg) {
        return call1(index, instance, arg);
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg) {
        return call1(index, instance, arg);
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg) {
        return call1(index, instance, arg);
    }
}
