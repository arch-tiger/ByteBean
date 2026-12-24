package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.ReflectUtil;

/**
 * 方法访问器接口，提供高性能的方法调用能力。
 * 提供 {@code invoke0} / {@code invoke1} 零参与单参定长入口减少数组开销，
 * 以及基本类型返回值与单参特化方法避免装箱拆箱。
 * 基本类型返回值的零参定长入口为转发型 default 方法，语义等同传零长数组的变长入口。
 * <p>
 * 定位：公开调用入口，以 {@code sealed} 声明、仅 permits 聚合层 {@link MethodAccessors}，
 * 索引语义为覆盖继承链的统一索引。基础实现只实现机制接口 {@link RawMethodInvoker}，使用声明类局部索引，
 * 两个接口不互相继承。本接口不是扩展点，不保证外部实现兼容；调用方应经聚合层使用。
 * <p>
 * 所有入口的共同异常行为：
 * <ul>
 *   <li>{@code instance} 为 {@code null} 或基本类型参数为 {@code null} 抛 {@link NullPointerException}。</li>
 *   <li>索引越界、基本类型返回值特化入口返回类型不符抛 {@link IllegalArgumentException}。</li>
 *   <li>参数类型不符抛 {@link ClassCastException}。</li>
 *   <li>目标方法自身抛出的异常（含受检异常与 {@link Error}）原样透出，不包装；实参个数不符快速失败，异常类型不承诺统一。</li>
 * </ul>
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
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    Object invoke(int index, Object instance, Object... arguments);

    /**
     * 调用无参方法（定长入口，避免创建参数数组）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    Object invoke0(int index, Object instance);

    /**
     * 调用单参数方法（特化版本，避免创建参数数组）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg1     方法参数1
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    Object invoke1(int index, Object instance, Object arg1);

    /**
     * 调用指定索引的方法，返回 int 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（int 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 int
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    int intInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 long 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（long 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 long
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    long longInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 float 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（float 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 float
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    float floatInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 double 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（double 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 double
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    double doubleInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 boolean 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（boolean 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 boolean
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    boolean booleanInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 byte 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（byte 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 byte
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    byte byteInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 short 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（short 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 short
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
     */
    short shortInvoke(int index, Object instance, Object... arguments);

    /**
     * 调用指定索引的方法，返回 char 类型结果（避免装箱拆箱）。
     *
     * @param index     方法索引
     * @param instance  目标实例，非null
     * @param arguments 方法参数数组
     * @return 方法返回值（char 类型）
     * @throws IllegalArgumentException 如果索引超出范围或方法返回类型不是 char
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null或基本类型参数为null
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
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    default int intInvoke0(int index, Object instance) {
        return intInvoke(index, instance, ReflectUtil.EMPTY_PARAMS);
    }

    /**
     * 调用无参方法，返回 long 类型结果，语义同 {@link #longInvoke(int, Object, Object...)}。
     *
     * @param index    方法索引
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
     * 调用无参方法，返回 float 类型结果，语义同 {@link #floatInvoke(int, Object, Object...)}。
     *
     * @param index    方法索引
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
     * 调用无参方法，返回 double 类型结果，语义同 {@link #doubleInvoke(int, Object, Object...)}。
     *
     * @param index    方法索引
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
     * 调用无参方法，返回 boolean 类型结果，语义同 {@link #booleanInvoke(int, Object, Object...)}。
     *
     * @param index    方法索引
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
     * 调用无参方法，返回 byte 类型结果，语义同 {@link #byteInvoke(int, Object, Object...)}。
     *
     * @param index    方法索引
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
     * 调用无参方法，返回 short 类型结果，语义同 {@link #shortInvoke(int, Object, Object...)}。
     *
     * @param index    方法索引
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
     * 调用无参方法，返回 char 类型结果，语义同 {@link #charInvoke(int, Object, Object...)}。
     *
     * @param index    方法索引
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
     * 调用单参数方法，参数类型为 int（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      int 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeInt1(int index, Object instance, int arg);

    /**
     * 调用单参数方法，参数类型为 long（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      long 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeLong1(int index, Object instance, long arg);

    /**
     * 调用单参数方法，参数类型为 float（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      float 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeFloat1(int index, Object instance, float arg);

    /**
     * 调用单参数方法，参数类型为 double（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      double 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeDouble1(int index, Object instance, double arg);

    /**
     * 调用单参数方法，参数类型为 boolean（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      boolean 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeBoolean1(int index, Object instance, boolean arg);

    /**
     * 调用单参数方法，参数类型为 byte（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      byte 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeByte1(int index, Object instance, byte arg);

    /**
     * 调用单参数方法，参数类型为 short（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      short 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeShort1(int index, Object instance, short arg);

    /**
     * 调用单参数方法，参数类型为 char（避免自动装箱）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @param arg      char 类型参数
     * @return 方法返回值，void方法返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果参数类型不匹配
     * @throws NullPointerException     如果实例为null
     */
    Object invokeChar1(int index, Object instance, char arg);

}
