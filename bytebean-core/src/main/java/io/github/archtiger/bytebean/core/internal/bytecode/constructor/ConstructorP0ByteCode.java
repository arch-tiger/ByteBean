package io.github.archtiger.bytebean.core.internal.bytecode.constructor;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Constructor;

/**
 * {@code ConstructorInvoker.newInstance()} 的字节码实现。
 * <p>
 * 直接调用目标类的无参构造器；目标类不存在无参构造器时抛出
 * {@link IllegalArgumentException}。
 *
 * @author ZIJIDELU
 */
final class ConstructorP0ByteCode implements MethodBodyWriter {

    private final Class<?> targetClass;

    /**
     * 目标类的无参构造器；不存在时为 {@code null}
     */
    private final Constructor<?> noArgConstructor;

    /**
     * @param targetClass      目标类
     * @param noArgConstructor 目标类的无参构造器，不存在时传 {@code null}
     */
    ConstructorP0ByteCode(Class<?> targetClass, Constructor<?> noArgConstructor) {
        this.targetClass = targetClass;
        this.noArgConstructor = noArgConstructor;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 硬编码 INVOKESPECIAL <init>()V 在无无参构造器时会于运行时抛 NoSuchMethodError（Error），
        // 因此生成期先判定，缺失时改为抛 IllegalArgumentException。
        if (noArgConstructor == null) {
            e.throwIllegalArgument(MessagePrefixes.NO_NO_ARG_CONSTRUCTOR_PREFIX + targetClass.getName());
            return;
        }

        e.newObject(targetClass);
        e.dup();
        e.invokeConstructor(targetClass);
        e.returnValue(Object.class);
    }
}
