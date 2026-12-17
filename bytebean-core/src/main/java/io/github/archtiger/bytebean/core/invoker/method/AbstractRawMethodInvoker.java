package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.internal.support.constant.SharedArgs;

/**
 * 机制层方法调用器的零参定长入口实现：转发到同一实现的变长入口，共享零长参数数组。
 * <p>
 * 生成类与 {@code MethodHandleInvoker} 继承本类，使 {@link RawMethodInvoker} 的零参入口保持抽象，
 * 同时避免每个零参调用点分配参数数组；聚合层直接调用本类实现的入口，不再经过公开接口默认方法。
 *
 * @author ZIJIDELU
 */
@Internal
public abstract class AbstractRawMethodInvoker implements RawMethodInvoker {

    @Override
    public int intInvoke(int index, Object instance) {
        return intInvoke(index, instance, SharedArgs.EMPTY);
    }

    @Override
    public long longInvoke(int index, Object instance) {
        return longInvoke(index, instance, SharedArgs.EMPTY);
    }

    @Override
    public float floatInvoke(int index, Object instance) {
        return floatInvoke(index, instance, SharedArgs.EMPTY);
    }

    @Override
    public double doubleInvoke(int index, Object instance) {
        return doubleInvoke(index, instance, SharedArgs.EMPTY);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance) {
        return booleanInvoke(index, instance, SharedArgs.EMPTY);
    }

    @Override
    public byte byteInvoke(int index, Object instance) {
        return byteInvoke(index, instance, SharedArgs.EMPTY);
    }

    @Override
    public short shortInvoke(int index, Object instance) {
        return shortInvoke(index, instance, SharedArgs.EMPTY);
    }

    @Override
    public char charInvoke(int index, Object instance) {
        return charInvoke(index, instance, SharedArgs.EMPTY);
    }
}
