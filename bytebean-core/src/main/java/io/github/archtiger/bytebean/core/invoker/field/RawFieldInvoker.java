package io.github.archtiger.bytebean.core.invoker.field;

/**
 * 机制层字段访问器：只接受声明类内的局部索引，由聚合层完成统一索引 → 局部索引的唯一映射。
 * <p>
 * 与公开接口 {@link FieldInvoker} 不互相继承：基础实现（生成类 / {@code FieldVarHandleInvoker}）
 * 只实现本接口，聚合层 {@code FieldAccessors} 只实现公开接口。方法全部为抽象。
 * 所有入口的共同异常行为：索引越界、写入不可写字段、特化入口类型不符抛 {@link IllegalArgumentException}；
 * 实例类型与索引所属声明类不符抛 {@link ClassCastException}；实例为 {@code null} 或向基本类型字段写入 {@code null}
 * 抛 {@link NullPointerException}；通用入口 {@code get / set} 不做值类型校验，写入类型不兼容由 JVM 抛出
 * {@link ClassCastException}。
 */
public interface RawFieldInvoker {

    /**
     * 按声明类局部索引读取引用类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @return 字段值，字段为null时返回null
     * @throws IllegalArgumentException 如果索引超出范围
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    Object get(int index, Object instance);

    /**
     * 按声明类局部索引写入引用类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @param value    要设置的值，可为null
     * @throws IllegalArgumentException 如果索引超出范围或字段不可写
     * @throws ClassCastException       如果实例类型与索引所属声明类不符，或值与字段类型不兼容
     * @throws NullPointerException     如果实例为null
     */
    void set(int index, Object instance, Object value);

    /**
     * 按声明类局部索引读取 byte 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @return byte 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 byte
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    byte getByte(int index, Object instance);

    /**
     * 按声明类局部索引读取 short 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @return short 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 short
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    short getShort(int index, Object instance);

    /**
     * 按声明类局部索引读取 int 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @return int 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 int
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    int getInt(int index, Object instance);

    /**
     * 按声明类局部索引读取 long 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @return long 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 long
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    long getLong(int index, Object instance);

    /**
     * 按声明类局部索引读取 float 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @return float 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 float
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    float getFloat(int index, Object instance);

    /**
     * 按声明类局部索引读取 double 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @return double 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 double
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    double getDouble(int index, Object instance);

    /**
     * 按声明类局部索引读取 boolean 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @return boolean 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 boolean
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    boolean getBoolean(int index, Object instance);

    /**
     * 按声明类局部索引读取 char 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @return char 类型字段值
     * @throws IllegalArgumentException 如果索引超出范围或字段类型不是 char
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    char getChar(int index, Object instance);

    /**
     * 按声明类局部索引写入 byte 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @param value    要设置的 byte 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 byte
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    void setByte(int index, Object instance, byte value);

    /**
     * 按声明类局部索引写入 short 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @param value    要设置的 short 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 short
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    void setShort(int index, Object instance, short value);

    /**
     * 按声明类局部索引写入 int 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @param value    要设置的 int 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 int
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    void setInt(int index, Object instance, int value);

    /**
     * 按声明类局部索引写入 long 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @param value    要设置的 long 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 long
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    void setLong(int index, Object instance, long value);

    /**
     * 按声明类局部索引写入 float 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @param value    要设置的 float 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 float
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    void setFloat(int index, Object instance, float value);

    /**
     * 按声明类局部索引写入 double 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @param value    要设置的 double 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 double
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    void setDouble(int index, Object instance, double value);

    /**
     * 按声明类局部索引写入 boolean 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @param value    要设置的 boolean 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 boolean
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    void setBoolean(int index, Object instance, boolean value);

    /**
     * 按声明类局部索引写入 char 类型字段。
     *
     * @param index    声明类内局部字段索引
     * @param instance 目标实例，非null
     * @param value    要设置的 char 值
     * @throws IllegalArgumentException 如果索引超出范围、字段为final或字段类型不是 char
     * @throws ClassCastException       如果实例类型与索引所属声明类不符
     * @throws NullPointerException     如果实例为null
     */
    void setChar(int index, Object instance, char value);
}
