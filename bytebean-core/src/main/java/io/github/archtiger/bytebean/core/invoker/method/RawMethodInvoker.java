package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.internal.support.constant.SharedArgs;

/**
 * 机制层方法调用器：只接受声明类内的局部索引，由聚合层完成统一索引 → 局部索引的唯一映射。
 * <p>
 * 与公开接口 {@link MethodInvoker} 不互相继承：基础实现（生成类 / {@code MethodHandleInvoker}）
 * 只实现本接口，聚合层 {@code MethodAccessors} 只实现公开接口。
 * 除零参定长入口外方法全部为抽象；零参定长入口为 default 方法，转发同类型变长入口并共享零长数组。
 *
 * @author ZIJIDELU
 */
@Internal
public interface RawMethodInvoker {

    Object invoke(int index, Object instance, Object... arguments);

    Object invoke(int index, Object instance);

    Object invoke1(int index, Object instance, Object arg1);

    Object invoke2(int index, Object instance, Object arg1, Object arg2);

    Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3);

    Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4);

    Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5);

    int intInvoke(int index, Object instance, Object... arguments);

    long longInvoke(int index, Object instance, Object... arguments);

    float floatInvoke(int index, Object instance, Object... arguments);

    double doubleInvoke(int index, Object instance, Object... arguments);

    boolean booleanInvoke(int index, Object instance, Object... arguments);

    byte byteInvoke(int index, Object instance, Object... arguments);

    short shortInvoke(int index, Object instance, Object... arguments);

    char charInvoke(int index, Object instance, Object... arguments);

    default int intInvoke(int index, Object instance) {
        return intInvoke(index, instance, SharedArgs.EMPTY_PARAMS);
    }

    default long longInvoke(int index, Object instance) {
        return longInvoke(index, instance, SharedArgs.EMPTY_PARAMS);
    }

    default float floatInvoke(int index, Object instance) {
        return floatInvoke(index, instance, SharedArgs.EMPTY_PARAMS);
    }

    default double doubleInvoke(int index, Object instance) {
        return doubleInvoke(index, instance, SharedArgs.EMPTY_PARAMS);
    }

    default boolean booleanInvoke(int index, Object instance) {
        return booleanInvoke(index, instance, SharedArgs.EMPTY_PARAMS);
    }

    default byte byteInvoke(int index, Object instance) {
        return byteInvoke(index, instance, SharedArgs.EMPTY_PARAMS);
    }

    default short shortInvoke(int index, Object instance) {
        return shortInvoke(index, instance, SharedArgs.EMPTY_PARAMS);
    }

    default char charInvoke(int index, Object instance) {
        return charInvoke(index, instance, SharedArgs.EMPTY_PARAMS);
    }

    Object invokeInt1(int index, Object instance, int arg);

    Object invokeLong1(int index, Object instance, long arg);

    Object invokeFloat1(int index, Object instance, float arg);

    Object invokeDouble1(int index, Object instance, double arg);

    Object invokeBoolean1(int index, Object instance, boolean arg);

    Object invokeByte1(int index, Object instance, byte arg);

    Object invokeShort1(int index, Object instance, short arg);

    Object invokeChar1(int index, Object instance, char arg);
}
