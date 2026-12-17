package io.github.archtiger.bytebean.core.internal.invoker.method;

import io.github.archtiger.bytebean.core.invoker.method.AbstractRawMethodInvoker;
import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.WrongMethodTypeException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * 基于 MethodHandle 的方法调用器。
 * 当方法数量过多导致字节码生成不可行，或目标类无私有访问权时，作为回退策略使用。
 * 私有视图使用 privateLookupIn，公开视图使用 publicLookup 且只保留 public 方法。
 * 所有句柄适配为通用 (Object, Object...)Object 签名，便于 invokeExact 在固定参数分支上直接调用。
 */
@Internal
public final class MethodHandleInvoker extends AbstractRawMethodInvoker {

    /**
     * 私有视图缓存，按目标 Class 索引。单层弱键弱值，随 Class 卸载回收。
     */
    private static final Cache<Class<?>, MethodHandleInvoker> PRIVATE_INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    /**
     * 公开视图缓存，与私有视图分开缓存，避免同一 Class 的两种视图互相顶替。
     */
    private static final Cache<Class<?>, MethodHandleInvoker> PUBLIC_INVOKER_CACHE =
            Caffeine.newBuilder().weakKeys().weakValues().build();

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 无参调用的共享空数组；接口允许 null 参数数组表示无参，零长数组可安全共享。
     */
    private static final Object[] EMPTY_ARGUMENTS = new Object[0];

    private final MethodHandle[] methodHandles;

    /**
     * 与方法句柄同索引对应的方法声明返回类型，用于基本类型返回值特化入口的前置校验。
     */
    private final Class<?>[] declaredReturnTypes;

    private MethodHandleInvoker(MethodHandle[] methodHandles, Class<?>[] declaredReturnTypes) {
        this.methodHandles = methodHandles;
        this.declaredReturnTypes = declaredReturnTypes;
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= methodHandles.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
        }
    }

    // 特化入口按声明返回类型判定，不能依赖结果值：方法返回 null 时结果无法反推声明类型
    private void checkReturnType(int index, Class<?> expectedType) {
        checkIndex(index);
        final Class<?> declaredType = declaredReturnTypes[index];
        if (declaredType != expectedType) {
            throw new IllegalArgumentException("Method return type at index " + index + " is "
                    + declaredType.getTypeName() + ", expected " + expectedType.getTypeName());
        }
    }

    /**
     * 返回目标类的私有视图方法调用器，缓存有效期内同一 Class 复用同一实例。
     *
     * @param targetClass 声明类
     * @return MethodHandleInvoker 实例
     */
    public static MethodHandleInvoker of(Class<?> targetClass) {
        return PRIVATE_INVOKER_CACHE.get(targetClass, type -> create(type, false));
    }

    /**
     * 返回目标类的私有视图方法调用器；构建失败时返回 null，供上层按失败处理。
     *
     * @param targetClass 声明类
     * @return MethodHandleInvoker 实例；构建失败为 null
     */
    @Nullable
    public static MethodHandleInvoker tryOf(Class<?> targetClass) {
        return tryOf(targetClass, false);
    }

    /**
     * 返回目标类方法调用器；构建失败时返回 null，供上层按失败处理。
     *
     * @param targetClass 声明类
     * @param publicOnly  为 true 时使用 publicLookup 且只保留 public 方法
     * @return MethodHandleInvoker 实例；构建失败为 null
     */
    @Nullable
    public static MethodHandleInvoker tryOf(Class<?> targetClass, boolean publicOnly) {
        final Cache<Class<?>, MethodHandleInvoker> cache =
                publicOnly ? PUBLIC_INVOKER_CACHE : PRIVATE_INVOKER_CACHE;
        try {
            return cache.get(targetClass, type -> create(type, publicOnly));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * 解析方法并构建访问器实例。
     *
     * @param targetClass 声明类
     * @param publicOnly  为 true 时使用 publicLookup 且只保留 public 方法
     * @return MethodHandleInvoker 实例
     */
    private static MethodHandleInvoker create(Class<?> targetClass, boolean publicOnly) {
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
            final Class<?>[] declaredReturnTypes = new Class<?>[size];

            for (int i = 0; i < size; i++) {
                final Method method = methods.get(i);
                declaredReturnTypes[i] = method.getReturnType();
                try {
                    final MethodHandle methodHandle = lookup.unreflect(method);
                    final MethodType genericType = MethodType.genericMethodType(method.getParameterCount() + 1);
                    methodHandles[i] = methodHandle.asType(genericType);
                } catch (IllegalAccessException e) {
                    throw new RuntimeException(e);
                }
            }

            return new MethodHandleInvoker(methodHandles, declaredReturnTypes);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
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
        final Object[] actualArguments = arguments == null ? EMPTY_ARGUMENTS : arguments;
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
        } catch (WrongMethodTypeException e) {
            throw new IllegalArgumentException("Method argument types do not match at index " + index, e);
        } catch (RuntimeException | Error e) {
            // 运行时异常与 Error 直接重抛；受检异常在下方以 sneaky-throw 原样抛出，与字节码路径一致。
            throw e;
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    // 固定参数入口直接 invokeExact，不经过 Object... 数组，避免每次调用分配参数数组。
    private Object call0(int index, Object instance) {
        checkIndex(index);
        try {
            return methodHandles[index].invokeExact(instance);
        } catch (WrongMethodTypeException e) {
            throw new IllegalArgumentException("Method argument types do not match at index " + index, e);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    private Object call1(int index, Object instance, Object arg1) {
        checkIndex(index);
        try {
            return methodHandles[index].invokeExact(instance, arg1);
        } catch (WrongMethodTypeException e) {
            throw new IllegalArgumentException("Method argument types do not match at index " + index, e);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    private Object call2(int index, Object instance, Object arg1, Object arg2) {
        checkIndex(index);
        try {
            return methodHandles[index].invokeExact(instance, arg1, arg2);
        } catch (WrongMethodTypeException e) {
            throw new IllegalArgumentException("Method argument types do not match at index " + index, e);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    private Object call3(int index, Object instance, Object arg1, Object arg2, Object arg3) {
        checkIndex(index);
        try {
            return methodHandles[index].invokeExact(instance, arg1, arg2, arg3);
        } catch (WrongMethodTypeException e) {
            throw new IllegalArgumentException("Method argument types do not match at index " + index, e);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    private Object call4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4) {
        checkIndex(index);
        try {
            return methodHandles[index].invokeExact(instance, arg1, arg2, arg3, arg4);
        } catch (WrongMethodTypeException e) {
            throw new IllegalArgumentException("Method argument types do not match at index " + index, e);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    private Object call5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
        checkIndex(index);
        try {
            return methodHandles[index].invokeExact(instance, arg1, arg2, arg3, arg4, arg5);
        } catch (WrongMethodTypeException e) {
            throw new IllegalArgumentException("Method argument types do not match at index " + index, e);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw sneakyThrow(e);
        }
    }

    @Override
    public Object invoke(int index, Object instance, Object... arguments) {
        return call(index, instance, arguments);
    }

    @Override
    public Object invoke(int index, Object instance) {
        return call0(index, instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg) {
        return call1(index, instance, arg);
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg1, Object arg2) {
        return call2(index, instance, arg1, arg2);
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3) {
        return call3(index, instance, arg1, arg2, arg3);
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4) {
        return call4(index, instance, arg1, arg2, arg3, arg4);
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
        return call5(index, instance, arg1, arg2, arg3, arg4, arg5);
    }

    @Override
    public int intInvoke(int index, Object instance, Object... arguments) {
        checkReturnType(index, int.class);
        try {
            return (int) callUnchecked(index, instance, arguments);
        } catch (ClassCastException e) {
            throw new IllegalArgumentException("Method result at index " + index + " is not " + int.class.getTypeName());
        }
    }

    @Override
    public long longInvoke(int index, Object instance, Object... arguments) {
        checkReturnType(index, long.class);
        try {
            return (long) callUnchecked(index, instance, arguments);
        } catch (ClassCastException e) {
            throw new IllegalArgumentException("Method result at index " + index + " is not " + long.class.getTypeName());
        }
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... arguments) {
        checkReturnType(index, float.class);
        try {
            return (float) callUnchecked(index, instance, arguments);
        } catch (ClassCastException e) {
            throw new IllegalArgumentException("Method result at index " + index + " is not " + float.class.getTypeName());
        }
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... arguments) {
        checkReturnType(index, double.class);
        try {
            return (double) callUnchecked(index, instance, arguments);
        } catch (ClassCastException e) {
            throw new IllegalArgumentException("Method result at index " + index + " is not " + double.class.getTypeName());
        }
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... arguments) {
        checkReturnType(index, boolean.class);
        try {
            return (boolean) callUnchecked(index, instance, arguments);
        } catch (ClassCastException e) {
            throw new IllegalArgumentException("Method result at index " + index + " is not " + boolean.class.getTypeName());
        }
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... arguments) {
        checkReturnType(index, byte.class);
        try {
            return (byte) callUnchecked(index, instance, arguments);
        } catch (ClassCastException e) {
            throw new IllegalArgumentException("Method result at index " + index + " is not " + byte.class.getTypeName());
        }
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... arguments) {
        checkReturnType(index, short.class);
        try {
            return (short) callUnchecked(index, instance, arguments);
        } catch (ClassCastException e) {
            throw new IllegalArgumentException("Method result at index " + index + " is not " + short.class.getTypeName());
        }
    }

    @Override
    public char charInvoke(int index, Object instance, Object... arguments) {
        checkReturnType(index, char.class);
        try {
            return (char) callUnchecked(index, instance, arguments);
        } catch (ClassCastException e) {
            throw new IllegalArgumentException("Method result at index " + index + " is not " + char.class.getTypeName());
        }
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
