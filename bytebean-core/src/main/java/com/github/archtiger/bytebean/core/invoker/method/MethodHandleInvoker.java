package com.github.archtiger.bytebean.core.invoker.method;

import com.github.archtiger.bytebean.core.support.model.MethodGroup;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

/**
 * 基于 MethodHandle 的方法调用器。
 * 当方法数量过多导致字节码生成不可行时，作为回退策略使用。
 * 所有句柄适配为通用 (Object, Object...)Object 签名，便于 invokeExact 在固定参数分支上直接调用。
 */
public final class MethodHandleInvoker implements MethodInvoker {

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /** 无参调用的共享空数组；接口允许 null 参数数组表示无参，零长数组可安全共享。 */
    private static final Object[] EMPTY_ARGUMENTS = new Object[0];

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
     * @param targetClass 声明类
     * @return MethodHandleInvoker 实例
     */
    public static MethodHandleInvoker of(Class<?> targetClass) {
        try {
            MethodGroup methodGroup = MethodGroup.of(targetClass).filterDeclared(targetClass);
            MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            int size = methodGroup.methodAllList().size();
            MethodHandle[] methodHandles = new MethodHandle[size];

            for (int i = 0; i < size; i++) {
                Method method = methodGroup.methodAllList().get(i).access().method();
                try {
                    MethodHandle methodHandle = privateLookup.unreflect(method);
                    MethodType genericType = MethodType.genericMethodType(method.getParameterCount() + 1);
                    methodHandles[i] = methodHandle.asType(genericType);
                } catch (IllegalAccessException e) {
                    throw new RuntimeException(e);
                }
            }

            return new MethodHandleInvoker(methodHandles);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    private Object call(int index, Object instance, Object... arguments) {
        checkIndex(index);
        // 接口约定 null 参数数组表示无参方法，先归一为空数组，避免读取 length 时 NPE。
        final Object[] actualArguments = arguments == null ? EMPTY_ARGUMENTS : arguments;
        try {
            return switch (actualArguments.length) {
                case 0 -> methodHandles[index].invokeExact(instance);
                case 1 -> methodHandles[index].invokeExact(instance, actualArguments[0]);
                case 2 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1]);
                case 3 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2]);
                case 4 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3]);
                case 5 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4]);
                case 6 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5]);
                case 7 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5], actualArguments[6]);
                case 8 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5], actualArguments[6], actualArguments[7]);
                case 9 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5], actualArguments[6], actualArguments[7], actualArguments[8]);
                case 10 -> methodHandles[index].invokeExact(instance, actualArguments[0], actualArguments[1], actualArguments[2], actualArguments[3], actualArguments[4], actualArguments[5], actualArguments[6], actualArguments[7], actualArguments[8], actualArguments[9]);
                default -> {
                    // invokeWithArguments 只展开一层数组，接收者与实参必须放在同一个扁平数组中。
                    // 若写成 (instance, arguments)，整个 arguments 会被当作第二个实参，实参数量与句柄类型不符。
                    Object[] allArguments = new Object[actualArguments.length + 1];
                    allArguments[0] = instance;
                    System.arraycopy(actualArguments, 0, allArguments, 1, actualArguments.length);
                    yield methodHandles[index].invokeWithArguments(allArguments);
                }
            };
        } catch (RuntimeException e) {
            throw e;
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public Object invoke(int index, Object instance, Object... arguments) {
        return call(index, instance, arguments);
    }

    @Override
    public Object invoke(int index, Object instance) {
        return call(index, instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg) {
        return call(index, instance, arg);
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg1, Object arg2) {
        return call(index, instance, arg1, arg2);
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3) {
        return call(index, instance, arg1, arg2, arg3);
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4) {
        return call(index, instance, arg1, arg2, arg3, arg4);
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
        return call(index, instance, arg1, arg2, arg3, arg4, arg5);
    }

    @Override
    public int intInvoke(int index, Object instance, Object... arguments) {
        return (int) call(index, instance, arguments);
    }

    @Override
    public long longInvoke(int index, Object instance, Object... arguments) {
        return (long) call(index, instance, arguments);
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... arguments) {
        return (float) call(index, instance, arguments);
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... arguments) {
        return (double) call(index, instance, arguments);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... arguments) {
        return (boolean) call(index, instance, arguments);
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... arguments) {
        return (byte) call(index, instance, arguments);
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... arguments) {
        return (short) call(index, instance, arguments);
    }

    @Override
    public char charInvoke(int index, Object instance, Object... arguments) {
        return (char) call(index, instance, arguments);
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg) {
        return call(index, instance, arg);
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg) {
        return call(index, instance, arg);
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg) {
        return call(index, instance, arg);
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg) {
        return call(index, instance, arg);
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg) {
        return call(index, instance, arg);
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg) {
        return call(index, instance, arg);
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg) {
        return call(index, instance, arg);
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg) {
        return call(index, instance, arg);
    }
}
