package com.github.archtiger.bytebean.core.invoker.constructor;

import com.github.archtiger.bytebean.core.bytecode.constructor.ConstructorByteCodeInvokerGenerator;
import com.github.archtiger.bytebean.core.support.model.BytecodeGenerateResult;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;

/**
 * 基于字节码生成的构造器访问器。
 * <p>
 * 通过 {@link ConstructorByteCodeInvokerGenerator} 获取目标类对应的访问器类并创建实例，
 * 所有调用直接委托给生成的实例。生成失败时 {@link #of(Class)} 返回 null。
 *
 * @author archtiger
 */
public final class ConstructorByteCodeInvoker implements ConstructorInvoker {
    private final ConstructorInvoker constructorInvoker;

    private ConstructorByteCodeInvoker(ConstructorInvoker constructorInvoker) {
        this.constructorInvoker = constructorInvoker;
    }

    @Nullable
    public static ConstructorByteCodeInvoker of(Class<?> targetClass) {
        final BytecodeGenerateResult<Class<? extends ConstructorInvoker>> classBytecodeGenerateResult =
                ConstructorByteCodeInvokerGenerator.generateClass(targetClass);
        if (!classBytecodeGenerateResult.ok()) {
            return null;
        }

        try {

            final Class<? extends ConstructorInvoker> invokerClass = classBytecodeGenerateResult.invokerClass();
            assert invokerClass != null;
            final ConstructorInvoker constructorInvoker = invokerClass.getDeclaredConstructor().newInstance();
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
