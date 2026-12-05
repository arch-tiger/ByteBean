package com.github.archtiger.bytebean.core.invoker.method;

import com.github.archtiger.bytebean.core.support.model.MethodGroup;
import com.github.archtiger.bytebean.core.support.constant.MessagePrefixes;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

/**
 * 基于MethodHandle的方法调用器，为大量方法场景提供高性能调用能力。
 * <p>
 * 当类的方法数量超过阈值（默认400）时，使用MethodHandle实现而非字节码生成，
 * 避免了生成过大字节码导致的类加载性能问题。
 * <p>
 * <b>数据结构：</b>
 * <ul>
 *   <li>methodHandles - 调用句柄数组，按声明类局部索引排列</li>
 * </ul>
 *
 * @author ArchTiger
 */
public final class MethodHandleInvoker implements MethodInvoker {

    /**
     * MethodHandles.Lookup实例，用于创建MethodHandle。
     */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 调用句柄数组，按声明类局部索引排列。
     * 每个句柄均已适配为通用的 (Object, Object...)Object 签名，
     * 便于 call() 使用 invokeExact 在固定参数个数分支上直接调用。
     */
    private final MethodHandle[] methodHandles;

    /**
     * 私有构造器：仅由 {@link #of(Class)} 组装调用句柄后创建实例。
     *
     * @param methodHandles 按声明类局部索引排列的调用句柄数组
     */
    private MethodHandleInvoker(MethodHandle[] methodHandles) {
        this.methodHandles = methodHandles;
    }

    /**
     * 校验局部索引，统一与字节码路径的非法索引异常契约。
     *
     * @param index 声明类局部索引
     * @throws IllegalArgumentException 索引越界时抛出
     */
    private void checkIndex(int index) {
        if (index < 0 || index >= methodHandles.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
        }
    }

    /**
     * 创建基于 MethodHandle 的方法调用器，只处理声明类自身声明的方法。
     *
     * @param targetClass 声明类
     * @return MethodHandleInvoker 实例
     */
    public static MethodHandleInvoker of(Class<?> targetClass) {
        try {
            // 基础 invoker 只处理 targetClass 自己声明的方法：先取目标类全局视图，再丢弃非当前类方法。
            MethodGroup methodGroup = MethodGroup.of(targetClass).filterDeclared(targetClass);
            // 获取带私有访问权限的 Lookup，以便解析 private 等非公开方法。
            MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            int size = methodGroup.methodAllList().size();

            // 调用句柄数组，下标即声明类局部索引，与 methodAllList 的顺序一一对应。
            MethodHandle[] methodHandles = new MethodHandle[size];

            for (int i = 0; i < size; i++) {
                // 统一从 access() 取得 MethodAccess，再获取底层反射方法。
                Method method = methodGroup.methodAllList().get(i).access().method();
                try {
                    MethodHandle methodHandle = privateLookup.unreflect(method);
                    // 核心优化：将MethodHandle适配为通用的 (Object, Object...)Object 类型，
                    // 避免调用时产生装箱/拆箱以外的额外适配；receiver 计入参数，故参数个数为 method 参数数 + 1。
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

    /**
     * 通过通用 MethodHandle 执行调用，统一所有特化 API 的索引与参数语义。
     *
     * @param index     声明类局部索引
     * @param instance  目标实例
     * @param arguments 调用参数
     * @return 方法返回值
     */
    private Object call(int index, Object instance, Object... arguments) {
        checkIndex(index);
        try {
            return switch (arguments.length) {
                case 0 -> methodHandles[index].invokeExact(instance);
                case 1 -> methodHandles[index].invokeExact(instance, arguments[0]);
                case 2 -> methodHandles[index].invokeExact(instance, arguments[0], arguments[1]);
                case 3 -> methodHandles[index].invokeExact(instance, arguments[0], arguments[1], arguments[2]);
                case 4 -> methodHandles[index].invokeExact(instance, arguments[0], arguments[1], arguments[2], arguments[3]);
                case 5 -> methodHandles[index].invokeExact(instance, arguments[0], arguments[1], arguments[2], arguments[3], arguments[4]);
                case 6 -> methodHandles[index].invokeExact(instance, arguments[0], arguments[1], arguments[2], arguments[3], arguments[4], arguments[5]);
                case 7 -> methodHandles[index].invokeExact(instance, arguments[0], arguments[1], arguments[2], arguments[3], arguments[4], arguments[5], arguments[6]);
                case 8 -> methodHandles[index].invokeExact(instance, arguments[0], arguments[1], arguments[2], arguments[3], arguments[4], arguments[5], arguments[6], arguments[7]);
                case 9 -> methodHandles[index].invokeExact(instance, arguments[0], arguments[1], arguments[2], arguments[3], arguments[4], arguments[5], arguments[6], arguments[7], arguments[8]);
                case 10 -> methodHandles[index].invokeExact(instance, arguments[0], arguments[1], arguments[2], arguments[3], arguments[4], arguments[5], arguments[6], arguments[7], arguments[8], arguments[9]);
                default -> methodHandles[index].invokeWithArguments(instance, arguments);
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
