package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.FieldAccessors;

/**
 * 字段访问器接口，提供高性能的字段读写能力。
 * 实现类通过字节码生成或 VarHandle 技术优化访问性能。
 * <p>
 * 索引分层：聚合层 {@link FieldAccessors} 对外暴露覆盖继承链的统一索引，基础层实现
 * （字节码生成类 / {@code FieldVarHandleInvoker}）只接受声明类内的局部索引，二者通过机制接口
 * {@link RawFieldInvoker} 隔离，两个接口不互相继承。
 * <p>
 * 定位：公开调用入口，以 {@code sealed} 声明、仅 permits 聚合层 {@link FieldAccessors}；本接口不是扩展点，
 * 不保证外部实现兼容；新增入口可能以 {@code default} 方法提供。调用方应经聚合层使用。
 * <p>
 * 所有入口的共同异常行为：
 * <ul>
 *   <li>{@code instance} 为 {@code null} 抛 {@link NullPointerException}。</li>
 *   <li>{@code instance} 的类型与索引所属声明类不符抛 {@link ClassCastException}。</li>
 *   <li>索引越界、写入不可写字段、特化入口类型不符统一抛 {@link IllegalArgumentException}。</li>
 *   <li>通用入口 {@code get / set} 不做值类型校验，类型不符由 JVM 的
 *       {@link ClassCastException} 兜底；写入基本类型字段时 {@code value} 为 {@code null}
 *       抛 {@link NullPointerException}。</li>
 * </ul>
 */
public sealed interface FieldInvoker permits FieldAccessors {

    /**
     * 读取指定索引的字段值（引用类型）。
     *
     * @param index    字段索引，由 {@link FieldAccessors#getterIndexOfName(String)} 查询
     * @param instance 目标对象实例，非null
     * @return 字段值，如果字段为null则返回null
     * @throws IllegalArgumentException 如果索引超出范围
     */
    Object get(int index, Object instance);

    /**
     * 设置指定索引的字段值（引用类型）。
     *
     * @param index    字段索引，由 {@link FieldAccessors#setterIndexOfName(String)} 查询
     * @param instance 目标对象实例，非null
     * @param value    要设置的值，可为null
     * @throws IllegalArgumentException 如果索引超出范围或字段不可写
     */
    void set(int index, Object instance, Object value);

    // 基本类型 getter

    /**
     * 读取指定索引的 byte 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @return byte 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 byte
     */
    byte getByte(int index, Object instance);

    /**
     * 读取指定索引的 short 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @return short 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 short
     */
    short getShort(int index, Object instance);

    /**
     * 读取指定索引的 int 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @return int 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 int
     */
    int getInt(int index, Object instance);

    /**
     * 读取指定索引的 long 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @return long 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 long
     */
    long getLong(int index, Object instance);

    /**
     * 读取指定索引的 float 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @return float 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 float
     */
    float getFloat(int index, Object instance);

    /**
     * 读取指定索引的 double 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @return double 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 double
     */
    double getDouble(int index, Object instance);

    /**
     * 读取指定索引的 boolean 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @return boolean 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 boolean
     */
    boolean getBoolean(int index, Object instance);

    /**
     * 读取指定索引的 char 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @return char 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 char
     */
    char getChar(int index, Object instance);

    // 基本类型 setter

    /**
     * 设置指定索引的 byte 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @param value    要设置的 byte 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 byte
     */
    void setByte(int index, Object instance, byte value);

    /**
     * 设置指定索引的 short 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @param value    要设置的 short 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 short
     */
    void setShort(int index, Object instance, short value);

    /**
     * 设置指定索引的 int 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @param value    要设置的 int 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 int
     */
    void setInt(int index, Object instance, int value);

    /**
     * 设置指定索引的 long 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @param value    要设置的 long 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 long
     */
    void setLong(int index, Object instance, long value);

    /**
     * 设置指定索引的 float 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @param value    要设置的 float 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 float
     */
    void setFloat(int index, Object instance, float value);

    /**
     * 设置指定索引的 double 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @param value    要设置的 double 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 double
     */
    void setDouble(int index, Object instance, double value);

    /**
     * 设置指定索引的 boolean 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @param value    要设置的 boolean 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 boolean
     */
    void setBoolean(int index, Object instance, boolean value);

    /**
     * 设置指定索引的 char 类型字段值。
     *
     * @param index    字段索引
     * @param instance 目标对象实例，非null
     * @param value    要设置的 char 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 char
     */
    void setChar(int index, Object instance, char value);
}
