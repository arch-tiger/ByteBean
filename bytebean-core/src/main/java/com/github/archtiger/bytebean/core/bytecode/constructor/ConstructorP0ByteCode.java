package com.github.archtiger.bytebean.core.bytecode.constructor;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * {@code ConstructorInvoker.newInstance()} 的字节码实现。
 * <p>
 * 为无参构造器生成最简洁的调用字节码。指令一律通过
 * {@link ByteCodeEmitter} 发出，本类不直接引用 ASM 类型（ASM 隔离在 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
final class ConstructorP0ByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 构造器列表（索引 0 决定 newInstance() 行为） */
    private final List<ConstructorAccessMeta> constructors;

    public ConstructorP0ByteCode(Class<?> targetClass, List<ConstructorAccessMeta> constructors) {
        this.targetClass = targetClass;
        this.constructors = constructors;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 索引 0 构造器为 newInstance() 按约定要调用的构造器。
        // 若无参构造器不存在（索引 0 为有参构造器），改为抛 IllegalArgumentException 对齐 JDK 原生反射，
        // 避免原实现硬编码 INVOKESPECIAL <init>()V 运行时抛 NoSuchMethodError（Error）违反 RuntimeException 契约。
        Constructor<?> firstConstructor = constructors.get(0).constructor();
        int expected = firstConstructor.getParameterCount();
        if (expected != 0) {
            e.pushInt(0);
            e.throwArgumentCountMismatch(expected);
            return;
        }

        e.newObject(targetClass);
        e.dup();
        e.invokeConstructor(targetClass);
        e.returnValue(Object.class);
    }
}
