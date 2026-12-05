package com.github.archtiger.bytebean.core.invoker.constructor;

import com.github.archtiger.bytebean.core.bytecode.constructor.ConstructorByteCodeInvokerGenerator;
import com.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;

/**
 * 基于字节码生成实现的构造器访问器，通过 {@link ConstructorByteCodeInvokerGenerator} 获取生成类并委托。
 * 生成失败时 {@link #of(Class)} 返回 null，上层应回退到 MethodHandle 路径。
 */
public final class ConstructorByteCodeInvoker implements ConstructorInvoker {
    private final ConstructorInvoker constructorInvoker;

    private ConstructorByteCodeInvoker(ConstructorInvoker constructorInvoker) {
        this.constructorInvoker = constructorInvoker;
    }

    @Nullable
    public static ConstructorByteCodeInvoker of(Class<?> targetClass) {
        final ByteCodeGenerateResult<Class<? extends ConstructorInvoker>> classByteCodeGenerateResult =
                ConstructorByteCodeInvokerGenerator.generateClass(targetClass);
        if (!classByteCodeGenerateResult.ok()) {
            return null;
        }

        try {

            final Class<? extends ConstructorInvoker> invokerClass = classByteCodeGenerateResult.invokerClass();
            final ConstructorInvoker constructorInvoker = Objects.requireNonNull(invokerClass).getDeclaredConstructor().newInstance();
            return new ConstructorByteCodeInvoker(constructorInvoker);

        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }

    }

    @Override
    public Object newInstance(int index, Object... args) {
        return constructorInvoker.newInstance(index, args);
    }

    @Override
    public Object newInstance() {
        return constructorInvoker.newInstance();
    }
}
