package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.ReflectUtil;

/**
 * 方法访问器接口，提供高性能的方法调用能力。
 * 提供多参数特化方法（invoke1~invoke5）减少数组开销，
 * 以及基本类型返回值特化方法避免装箱拆箱。
 * 基本类型返回值的零参定长入口为转发型 default 方法，语义等同传零长数组的变长入口。
 * <p>
 * 定位：公开调用入口，以 {@code sealed} 声明、仅 permits 聚合层 {@link MethodAccessors}，
 * 索引语义为覆盖继承链的统一索引。基础实现只实现机制接口 {@link RawMethodInvoker}，使用声明类局部索引，
 * 两个接口不互相继承。本接口不是扩展点，不保证外部实现兼容；调用方应经聚合层使用。
 */
public sealed interface MethodInvoker permits MethodAccessors {
    /**
     * 调用指定索引的方法。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组，可为null表示无参方法
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws RuntimeException         如果方法调用失败
     */
    Object invoke(int index, Object instance, Object... arguments);

    /**
     * 调用无参方法。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     */
    Object invoke(int index, Object instance);

    /**
     * 调用单参数方法（特化版本，避免创建参数数组）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg1     方法参数1
     * @return 方法返回值
     */
    Object invoke1(int index, Object instance, Object arg1);

    /**
     * 调用双参数方法（特化版本，避免创建参数数组）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg1     方法参数1
     * @param arg2     方法参数2
     * @return 方法返回值
     */
    Object invoke2(int index, Object instance, Object arg1, Object arg2);

    /**
     * 调用三参数方法（特化版本，避免创建参数数组）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg1     方法参数1
     * @param arg2     方法参数2
     * @param arg3     方法参数3
     * @return 方法返回值
     */
    Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3);

    /**
     * 调用四参数方法（特化版本，避免创建参数数组）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg1     方法参数1
     * @param arg2     方法参数2
     * @param arg3     方法参数3
     * @param arg4     方法参数4
     * @return 方法返回值
     */
    Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4);

    /**
     * 调用五参数方法（特化版本，避免创建参数数组）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg1     方法参数1
     * @param arg2     方法参数2
     * @param arg3     方法参数3
     * @param arg4     方法参数4
     * @param arg5     方法参数5
     * @return 方法返回值
     */
    Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5);

    /**
     * 调用指定索引的方法，返回 int 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（int 类型）
     * @throws IllegalArgumentException 如果方法返回类型不是 int
     */
    int intInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 long 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（long 类型）
     * @throws IllegalArgumentException 如果方法返回类型不是 long
     */
    long longInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 float 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（float 类型）
     * @throws IllegalArgumentException 如果方法返回类型不是 float
     */
    float floatInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 double 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（double 类型）
     * @throws IllegalArgumentException 如果方法返回类型不是 double
     */
    double doubleInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 boolean 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（boolean 类型）
     * @throws IllegalArgumentException 如果方法返回类型不是 boolean
     */
    boolean booleanInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 byte 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（byte 类型）
     * @throws IllegalArgumentException 如果方法返回类型不是 byte
     */
    byte byteInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 short 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（short 类型）
     * @throws IllegalArgumentException 如果方法返回类型不是 short
     */
    short shortInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 char 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（char 类型）
     * @throws IllegalArgumentException 如果方法返回类型不是 char
     */
    char charInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用无参方法，返回 int 类型结果（避免调用点分配零长参数数组）。
     * <p>
     * 与 {@code intInvoke(index, instance, new Object[0])} 语义完全一致：索引与返回类型校验、
     * 实例为 null、目标方法自身异常的表现均由变长入口决定。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（int 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 int
     */
    default int intInvoke(int index, Object instance) {
        return intInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 调用无参方法，返回 long 类型结果。语义同 {@link #longInvoke(int, Object, Object...)}。
     */
    default long longInvoke(int index, Object instance) {
        return longInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 调用无参方法，返回 float 类型结果。语义同 {@link #floatInvoke(int, Object, Object...)}。
     */
    default float floatInvoke(int index, Object instance) {
        return floatInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 调用无参方法，返回 double 类型结果。语义同 {@link #doubleInvoke(int, Object, Object...)}。
     */
    default double doubleInvoke(int index, Object instance) {
        return doubleInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 调用无参方法，返回 boolean 类型结果。语义同 {@link #booleanInvoke(int, Object, Object...)}。
     */
    default boolean booleanInvoke(int index, Object instance) {
        return booleanInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 调用无参方法，返回 byte 类型结果。语义同 {@link #byteInvoke(int, Object, Object...)}。
     */
    default byte byteInvoke(int index, Object instance) {
        return byteInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 调用无参方法，返回 short 类型结果。语义同 {@link #shortInvoke(int, Object, Object...)}。
     */
    default short shortInvoke(int index, Object instance) {
        return shortInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 调用无参方法，返回 char 类型结果。语义同 {@link #charInvoke(int, Object, Object...)}。
     */
    default char charInvoke(int index, Object instance) {
        return charInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 调用单参数方法，参数类型为 int（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      int 类型参数
     * @return 方法返回值
     */
    Object invokeInt1(int index, Object instance, int arg);

    /**
     * 调用单参数方法，参数类型为 long（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      long 类型参数
     * @return 方法返回值
     */
    Object invokeLong1(int index, Object instance, long arg);

    /**
     * 调用单参数方法，参数类型为 float（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      float 类型参数
     * @return 方法返回值
     */
    Object invokeFloat1(int index, Object instance, float arg);

    /**
     * 调用单参数方法，参数类型为 double（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      double 类型参数
     * @return 方法返回值
     */
    Object invokeDouble1(int index, Object instance, double arg);

    /**
     * 调用单参数方法，参数类型为 boolean（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      boolean 类型参数
     * @return 方法返回值
     */
    Object invokeBoolean1(int index, Object instance, boolean arg);

    /**
     * 调用单参数方法，参数类型为 byte（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      byte 类型参数
     * @return 方法返回值
     */
    Object invokeByte1(int index, Object instance, byte arg);

    /**
     * 调用单参数方法，参数类型为 short（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      short 类型参数
     * @return 方法返回值
     */
    Object invokeShort1(int index, Object instance, short arg);

    /**
     * 调用单参数方法，参数类型为 char（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      char 类型参数
     * @return 方法返回值
     */
    Object invokeChar1(int index, Object instance, char arg);

}

