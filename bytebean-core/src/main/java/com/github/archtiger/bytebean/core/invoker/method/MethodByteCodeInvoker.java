package com.github.archtiger.bytebean.core.invoker.method;

import com.github.archtiger.bytebean.core.bytecode.method.MethodByteCodeInvokerGenerator;
import com.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 基于字节码生成实现的方法访问器，通过 {@link MethodByteCodeInvokerGenerator} 获取生成类并委托。
 * 只处理目标类自身声明的方法。生成失败时 {@link #of(Class)} 返回 null，上层应回退到 MethodHandle 路径。
 */
public final class MethodByteCodeInvoker implements MethodInvoker {

    private final MethodInvoker methodInvoker;

    private MethodByteCodeInvoker(MethodInvoker methodInvoker) {
        this.methodInvoker = methodInvoker;
    }

    /**
     * @param targetClass 声明类，仅处理其自身声明的方法
     * @return 方法访问器；无法生成时为 null
     */
    @Nullable
    public static MethodByteCodeInvoker of(Class<?> targetClass) {
        final ByteCodeGenerateResult<Class<? extends MethodInvoker>> generateResult =
                MethodByteCodeInvokerGenerator.generateClass(targetClass);
        if (!generateResult.ok()) {
            return null;
        }
        try {
            final Class<? extends MethodInvoker> invokerClass = generateResult.invokerClass();
            final MethodInvoker methodInvoker = Objects.requireNonNull(invokerClass).getDeclaredConstructor().newInstance();
            return new MethodByteCodeInvoker(methodInvoker);
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * 把生成字节码的 CHECKCAST 失败转成公开契约约定的参数 / 返回类型不符异常。
     * <p>
     * 只转换 {@link ClassCastException}；基本类型参数 {@code null} 与 {@code null} 实例的
     * {@link NullPointerException} 属于另一类契约，必须原样透出。
     *
     * @param cause 生成类抛出的类型转换异常
     * @return 对外抛出的异常
     */
    private static IllegalArgumentException typeMismatch(ClassCastException cause) {
        return new IllegalArgumentException("Method argument or return type mismatch: " + cause.getMessage(), cause);
    }

    /**
     * 包装引用返回调用，隔离类型转换异常。
     *
     * @param call 实际调用
     * @return 调用结果
     */
    private Object guarded(Supplier<Object> call) {
        try {
            return call.get();
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    /**
     * 包装 int 返回调用。
     *
     * @param call 实际调用
     * @return 调用结果
     */
    private int guardedInt(IntSupplier call) {
        try {
            return call.getAsInt();
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    /**
     * 包装 long 返回调用。
     *
     * @param call 实际调用
     * @return 调用结果
     */
    private long guardedLong(LongSupplier call) {
        try {
            return call.getAsLong();
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    /**
     * 包装 double 返回调用。
     *
     * @param call 实际调用
     * @return 调用结果
     */
    private double guardedDouble(DoubleSupplier call) {
        try {
            return call.getAsDouble();
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    /**
     * 包装 boolean 返回调用。
     *
     * @param call 实际调用
     * @return 调用结果
     */
    private boolean guardedBoolean(BooleanSupplier call) {
        try {
            return call.getAsBoolean();
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    /**
     * 包装由装箱类型承载的浮点与窄基本类型返回调用。
     *
     * @param call 实际调用
     * @return 装箱后的调用结果
     */
    private Number guardedNumber(Supplier<Number> call) {
        try {
            return call.get();
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    /**
     * 包装 char 返回调用，Character 不继承 Number，需单独处理。
     *
     * @param call 实际调用
     * @return 调用结果
     */
    private char guardedChar(Supplier<Character> call) {
        try {
            return call.get();
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke(int index, Object instance, Object... arguments) {
        return guarded(() -> methodInvoker.invoke(index, instance, arguments));
    }

    @Override
    public Object invoke(int index, Object instance) {
        return guarded(() -> methodInvoker.invoke(index, instance));
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg1) {
        return guarded(() -> methodInvoker.invoke1(index, instance, arg1));
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg1, Object arg2) {
        return guarded(() -> methodInvoker.invoke2(index, instance, arg1, arg2));
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3) {
        return guarded(() -> methodInvoker.invoke3(index, instance, arg1, arg2, arg3));
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4) {
        return guarded(() -> methodInvoker.invoke4(index, instance, arg1, arg2, arg3, arg4));
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
        return guarded(() -> methodInvoker.invoke5(index, instance, arg1, arg2, arg3, arg4, arg5));
    }

    @Override
    public int intInvoke(int index, Object instance, Object... arguments) {
        return guardedInt(() -> methodInvoker.intInvoke(index, instance, arguments));
    }

    @Override
    public long longInvoke(int index, Object instance, Object... arguments) {
        return guardedLong(() -> methodInvoker.longInvoke(index, instance, arguments));
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... arguments) {
        return guardedNumber(() -> methodInvoker.floatInvoke(index, instance, arguments)).floatValue();
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... arguments) {
        return guardedDouble(() -> methodInvoker.doubleInvoke(index, instance, arguments));
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... arguments) {
        return guardedBoolean(() -> methodInvoker.booleanInvoke(index, instance, arguments));
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... arguments) {
        return guardedNumber(() -> methodInvoker.byteInvoke(index, instance, arguments)).byteValue();
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... arguments) {
        return guardedNumber(() -> methodInvoker.shortInvoke(index, instance, arguments)).shortValue();
    }

    @Override
    public char charInvoke(int index, Object instance, Object... arguments) {
        return guardedChar(() -> methodInvoker.charInvoke(index, instance, arguments));
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg) {
        return guarded(() -> methodInvoker.invokeInt1(index, instance, arg));
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg) {
        return guarded(() -> methodInvoker.invokeLong1(index, instance, arg));
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg) {
        return guarded(() -> methodInvoker.invokeFloat1(index, instance, arg));
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg) {
        return guarded(() -> methodInvoker.invokeDouble1(index, instance, arg));
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg) {
        return guarded(() -> methodInvoker.invokeBoolean1(index, instance, arg));
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg) {
        return guarded(() -> methodInvoker.invokeByte1(index, instance, arg));
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg) {
        return guarded(() -> methodInvoker.invokeShort1(index, instance, arg));
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg) {
        return guarded(() -> methodInvoker.invokeChar1(index, instance, arg));
    }
}
