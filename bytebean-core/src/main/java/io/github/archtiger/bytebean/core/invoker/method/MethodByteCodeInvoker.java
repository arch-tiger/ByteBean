package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.bytecode.method.MethodByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;

/**
 * 基于字节码生成实现的方法访问器，通过 {@link MethodByteCodeInvokerGenerator} 获取生成类并委托。
 * 只处理目标类自身声明的方法。生成失败时 {@link #of(Class)} 返回 null，上层应回退到 MethodHandle 路径。
 * <p>
 * 本类是纯工厂：所有入口直接把声明类局部索引交给生成类，不做索引校验或类型换算。
 * 合法性由 tableswitch 分派区间决定，default 是真实的非法索引异常路径，消息由生成类以原局部索引构造。
 * 同返回类型方法在 MethodGroup 排序下按参数桶形成连续段，返回类型特化入口以多段 tableswitch 直接分派。
 * 参数适配阶段的 ClassCastException 在调用点直接转 IAE，避免热路径 lambda 包装。
 */
public final class MethodByteCodeInvoker implements MethodInvoker {

    /**
     * 访问器实例缓存，按目标 Class 索引。Caffeine 弱键弱值，失败以空 Holder 缓存。
     */
    private static final Cache<Class<?>, Holder<MethodByteCodeInvoker>> INVOKER_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    private final MethodInvoker methodInvoker;

    private MethodByteCodeInvoker(MethodInvoker methodInvoker) {
        this.methodInvoker = methodInvoker;
    }

    /**
     * 返回目标声明类的方法访问器，缓存有效期内同一 Class 复用同一实例。
     *
     * @param targetClass 声明类，仅处理其自身声明的方法
     * @return 方法访问器；无法生成时为 null
     */
    @Nullable
    public static MethodByteCodeInvoker of(Class<?> targetClass) {
        return INVOKER_CACHE.get(targetClass, MethodByteCodeInvoker::create).value();
    }

    /**
     * 生成并实例化目标类的方法访问器。
     *
     * @param targetClass 声明类
     * @return 访问器 Holder；生成失败时为空 Holder
     */
    private static Holder<MethodByteCodeInvoker> create(Class<?> targetClass) {
        final ByteCodeGenerateResult<Class<? extends MethodInvoker>> generateResult =
                MethodByteCodeInvokerGenerator.generateClass(targetClass);
        if (!generateResult.ok()) {
            return Holder.empty();
        }
        try {
            final Class<? extends MethodInvoker> invokerClass = generateResult.invokerClass();
            final MethodInvoker methodInvoker = Objects.requireNonNull(invokerClass).getDeclaredConstructor().newInstance();
            return Holder.of(new MethodByteCodeInvoker(methodInvoker));
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * 把生成字节码的 CHECKCAST 失败转成公开契约约定的参数 / 返回类型不符异常。
     *
     * @param cause 生成类抛出的类型转换异常
     * @return 对外抛出的异常
     */
    private static IllegalArgumentException typeMismatch(ClassCastException cause) {
        return new IllegalArgumentException("Method argument or return type mismatch: " + cause.getMessage(), cause);
    }

    @Override
    public Object invoke(int index, Object instance, Object... arguments) {
        try {
            return methodInvoker.invoke(index, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke(int index, Object instance) {
        try {
            return methodInvoker.invoke(index, instance);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg1) {
        try {
            return methodInvoker.invoke1(index, instance, arg1);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg1, Object arg2) {
        try {
            return methodInvoker.invoke2(index, instance, arg1, arg2);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3) {
        try {
            return methodInvoker.invoke3(index, instance, arg1, arg2, arg3);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4) {
        try {
            return methodInvoker.invoke4(index, instance, arg1, arg2, arg3, arg4);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
        try {
            return methodInvoker.invoke5(index, instance, arg1, arg2, arg3, arg4, arg5);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public int intInvoke(int index, Object instance, Object... arguments) {
        try {
            return methodInvoker.intInvoke(index, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public long longInvoke(int index, Object instance, Object... arguments) {
        try {
            return methodInvoker.longInvoke(index, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... arguments) {
        try {
            return methodInvoker.floatInvoke(index, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... arguments) {
        try {
            return methodInvoker.doubleInvoke(index, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... arguments) {
        try {
            return methodInvoker.booleanInvoke(index, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... arguments) {
        try {
            return methodInvoker.byteInvoke(index, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... arguments) {
        try {
            return methodInvoker.shortInvoke(index, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public char charInvoke(int index, Object instance, Object... arguments) {
        try {
            return methodInvoker.charInvoke(index, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg) {
        try {
            return methodInvoker.invokeInt1(index, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg) {
        try {
            return methodInvoker.invokeLong1(index, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg) {
        try {
            return methodInvoker.invokeFloat1(index, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg) {
        try {
            return methodInvoker.invokeDouble1(index, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg) {
        try {
            return methodInvoker.invokeBoolean1(index, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg) {
        try {
            return methodInvoker.invokeByte1(index, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg) {
        try {
            return methodInvoker.invokeShort1(index, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg) {
        try {
            return methodInvoker.invokeChar1(index, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }
}
