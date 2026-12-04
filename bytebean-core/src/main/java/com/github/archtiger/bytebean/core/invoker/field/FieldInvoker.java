package com.github.archtiger.bytebean.core.invoker.field;

import com.github.archtiger.bytebean.core.FieldAccessors;

/**
 * 字段访问器接口，提供高性能的字段读写能力。
 * <p>
 * 该接口定义了对类字段的通用访问方法，支持引用类型和所有基本类型的读写操作。
 * 实现类通常通过字节码生成或 VarHandle 技术来优化字段访问性能，
 * 比传统反射方式快数倍。字段索引由 {@link FieldAccessors} 提供。
 * </p>
 * <p><b>使用示例：</b></p>
 * <pre>{@code
 * FieldInvokerFactory factory = FieldInvokerFactory.of(MyClass.class);
 * int ageIndex = factory.getFieldSetterIndex("age"); // 查询不到返回 -1
 *
 * // 写入字段
 * factory.setInt(ageIndex, instance, 25);
 *
 * // 读取字段
 * int age = factory.getInt(ageIndex, instance);
 * }</pre>
 *
 * @author ZIJIDELU
 */
public interface FieldInvoker {

    /**
     * 读取指定索引的字段值（引用类型）。
     *
     * @param index    字段索引，通过 {@code FieldInvokerFactory} 获取
     * @param instance 目标对象实例，非null
     * @return 字段值，如果字段为null则返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws RuntimeException       如果字段访问失败
     */
    Object get(int index, Object instance);

    /**
     * 设置指定索引的字段值（引用类型）。
     *
     * @param index    字段索引，通过 {@code FieldInvokerFactory} 获取
     * @param instance 目标对象实例，非null
     * @param value    要设置的值，可为null
     * @throws IllegalArgumentException 如果索引超出范围或字段为final
     * @throws RuntimeException       如果字段写入失败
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
