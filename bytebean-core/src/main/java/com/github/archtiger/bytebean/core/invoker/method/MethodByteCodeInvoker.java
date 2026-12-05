package com.github.archtiger.bytebean.core.invoker.method;

import com.github.archtiger.bytebean.core.bytecode.method.MethodByteCodeInvokerGenerator;
import com.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;

/**
 * 基于字节码生成实现的方法访问器。
 * <p>
 * 通过 {@link MethodByteCodeInvokerGenerator} 获取声明类对应的访问器类并创建实例，
 * 只处理该类自身声明的方法。生成失败时 {@link #of(Class)} 返回 null。
 *
 * @author archtiger
 */
public final class MethodByteCodeInvoker implements MethodInvoker {

    private final MethodInvoker methodInvoker;

    private MethodByteCodeInvoker(MethodInvoker methodInvoker) {
        this.methodInvoker = methodInvoker;
    }

    /**
     * 创建声明类对应的字节码方法访问器。
     *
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

    @Override
    public Object invoke(int index, Object instance, Object... arguments) {
        return methodInvoker.invoke(index, instance, arguments);
    }

    @Override
    public Object invoke(int index, Object instance) {
        return methodInvoker.invoke(index, instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg1) {
        return methodInvoker.invoke1(index, instance, arg1);
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg1, Object arg2) {
        return methodInvoker.invoke2(index, instance, arg1, arg2);
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3) {
        return methodInvoker.invoke3(index, instance, arg1, arg2, arg3);
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4) {
        return methodInvoker.invoke4(index, instance, arg1, arg2, arg3, arg4);
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
        return methodInvoker.invoke5(index, instance, arg1, arg2, arg3, arg4, arg5);
    }

    @Override
    public int intInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.intInvoke(index, instance, arguments);
    }

    @Override
    public long longInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.longInvoke(index, instance, arguments);
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.floatInvoke(index, instance, arguments);
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.doubleInvoke(index, instance, arguments);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.booleanInvoke(index, instance, arguments);
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.byteInvoke(index, instance, arguments);
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.shortInvoke(index, instance, arguments);
    }

    @Override
    public char charInvoke(int index, Object instance, Object... arguments) {
        return methodInvoker.charInvoke(index, instance, arguments);
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg) {
        return methodInvoker.invokeInt1(index, instance, arg);
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg) {
        return methodInvoker.invokeLong1(index, instance, arg);
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg) {
        return methodInvoker.invokeFloat1(index, instance, arg);
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg) {
        return methodInvoker.invokeDouble1(index, instance, arg);
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg) {
        return methodInvoker.invokeBoolean1(index, instance, arg);
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg) {
        return methodInvoker.invokeByte1(index, instance, arg);
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg) {
        return methodInvoker.invokeShort1(index, instance, arg);
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg) {
        return methodInvoker.invokeChar1(index, instance, arg);
    }
}
