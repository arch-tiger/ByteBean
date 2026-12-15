package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.support.Internal;

/**
 * 机制层构造器调用器：只接受声明类内的局部索引，由聚合层完成统一索引 → 局部索引的唯一映射。
 * <p>
 * 与公开接口 {@link ConstructorInvoker} 不互相继承：基础实现（生成类 / {@code ConstructorHandleInvoker} /
 * {@code ConstructorByteCodeInvoker}）只实现本接口，聚合层 {@code ConstructorAccessors} 只实现公开接口。
 *
 * @author ZIJIDELU
 */
@Internal
public interface RawConstructorInvoker {

    Object newInstance(int index, Object... args);

    Object newInstance();
}
