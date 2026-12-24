package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.ReflectUtil;

/**
 * 机制层方法调用器：只接受声明类内的局部索引，由聚合层完成统一索引 → 局部索引的唯一映射。
 * <p>
 * 与公开接口 {@link MethodInvoker} 不互相继承：基础实现（生成类 / {@code MethodHandleInvoker}）
 * 只实现本接口，聚合层 {@code MethodAccessors} 只实现公开接口。
 * 除零参定长入口外方法全部为抽象；零参定长入口为 default 方法，转发同类型变长入口并共享零长数组。
 * <p>
 * 所有入口的共同异常行为：索引越界、基本类型返回值特化入口返回类型不符抛 {@link IllegalArgumentException}；
 * 参数类型不符抛 {@link ClassCastException}；实例或基本类型参数为 {@code null} 抛 {@link NullPointerException}；
 * 目标方法自身抛出的异常（含受检异常与 {@link Error}）原样透出，实参个数不符快速失败、异常类型不承诺统一。
 */
public interface RawMethodInvoker {

    /**
     * 按声明类局部索引调用方法。
     *
     * @param index     声明类内局部方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组，可为null表示无参方法
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    Object invoke(int index, Object instance, Object... arguments);

    /**
     * 按声明类局部索引调用无参方法。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    Object invoke0(int index, Object instance);

    /**
     * 按声明类局部索引调用单参数方法。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @param arg1     方法参数1
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    Object invoke1(int index, Object instance, Object arg1);

    /**
     * 按声明类局部索引调用方法，返回 int 类型结果。
     *
     * @param index     声明类内局部方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（int 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 int
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    int intInvoke(int index, Object instance, Object... arguments);

    /**
     * 按声明类局部索引调用方法，返回 long 类型结果。
     *
     * @param index     声明类内局部方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（long 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 long
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    long longInvoke(int index, Object instance, Object... arguments);

    /**
     * 按声明类局部索引调用方法，返回 float 类型结果。
     *
     * @param index     声明类内局部方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（float 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 float
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    float floatInvoke(int index, Object instance, Object... arguments);

    /**
     * 按声明类局部索引调用方法，返回 double 类型结果。
     *
     * @param index     声明类内局部方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（double 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 double
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    double doubleInvoke(int index, Object instance, Object... arguments);

    /**
     * 按声明类局部索引调用方法，返回 boolean 类型结果。
     *
     * @param index     声明类内局部方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（boolean 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 boolean
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    boolean booleanInvoke(int index, Object instance, Object... arguments);

    /**
     * 按声明类局部索引调用方法，返回 byte 类型结果。
     *
     * @param index     声明类内局部方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（byte 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 byte
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    byte byteInvoke(int index, Object instance, Object... arguments);

    /**
     * 按声明类局部索引调用方法，返回 short 类型结果。
     *
     * @param index     声明类内局部方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（short 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 short
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    short shortInvoke(int index, Object instance, Object... arguments);

    /**
     * 按声明类局部索引调用方法，返回 char 类型结果。
     *
     * @param index     声明类内局部方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（char 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 char
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    char charInvoke(int index, Object instance, Object... arguments);

    /**
     * 按声明类局部索引调用无参方法，返回 int 类型结果，语义同 {@link #intInvoke(int, Object, Object...)}。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（int 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 int
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    default int intInvoke0(int index, Object instance) {
        return intInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 按声明类局部索引调用无参方法，返回 long 类型结果，语义同 {@link #longInvoke(int, Object, Object...)}。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（long 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 long
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    default long longInvoke0(int index, Object instance) {
        return longInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 按声明类局部索引调用无参方法，返回 float 类型结果，语义同 {@link #floatInvoke(int, Object, Object...)}。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（float 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 float
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    default float floatInvoke0(int index, Object instance) {
        return floatInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 按声明类局部索引调用无参方法，返回 double 类型结果，语义同 {@link #doubleInvoke(int, Object, Object...)}。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（double 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 double
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    default double doubleInvoke0(int index, Object instance) {
        return doubleInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 按声明类局部索引调用无参方法，返回 boolean 类型结果，语义同 {@link #booleanInvoke(int, Object, Object...)}。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（boolean 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 boolean
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    default boolean booleanInvoke0(int index, Object instance) {
        return booleanInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 按声明类局部索引调用无参方法，返回 byte 类型结果，语义同 {@link #byteInvoke(int, Object, Object...)}。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（byte 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 byte
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    default byte byteInvoke0(int index, Object instance) {
        return byteInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 按声明类局部索引调用无参方法，返回 short 类型结果，语义同 {@link #shortInvoke(int, Object, Object...)}。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（short 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 short
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    default short shortInvoke0(int index, Object instance) {
        return shortInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 按声明类局部索引调用无参方法，返回 char 类型结果，语义同 {@link #charInvoke(int, Object, Object...)}。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（char 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 char
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    default char charInvoke0(int index, Object instance) {
        return charInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 按声明类局部索引调用单参数方法，参数类型为 int。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @param arg      int 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeInt1(int index, Object instance, int arg);

    /**
     * 按声明类局部索引调用单参数方法，参数类型为 long。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @param arg      long 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeLong1(int index, Object instance, long arg);

    /**
     * 按声明类局部索引调用单参数方法，参数类型为 float。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @param arg      float 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeFloat1(int index, Object instance, float arg);

    /**
     * 按声明类局部索引调用单参数方法，参数类型为 double。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @param arg      double 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeDouble1(int index, Object instance, double arg);

    /**
     * 按声明类局部索引调用单参数方法，参数类型为 boolean。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @param arg      boolean 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeBoolean1(int index, Object instance, boolean arg);

    /**
     * 按声明类局部索引调用单参数方法，参数类型为 byte。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @param arg      byte 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeByte1(int index, Object instance, byte arg);

    /**
     * 按声明类局部索引调用单参数方法，参数类型为 short。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @param arg      short 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeShort1(int index, Object instance, short arg);

    /**
     * 按声明类局部索引调用单参数方法，参数类型为 char。
     *
     * @param index    声明类内局部方法索引
     * @param instance 目标实例，非null
     * @param arg      char 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeChar1(int index, Object instance, char arg);
}
