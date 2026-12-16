package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.support.Internal;

/**
 * 机制层字段访问器：只接受声明类内的局部索引，由聚合层完成统一索引 → 局部索引的唯一映射。
 * <p>
 * 与公开接口 {@link FieldInvoker} 不互相继承：基础实现（生成类 / {@code FieldVarHandleInvoker}）
 * 只实现本接口，聚合层 {@code FieldAccessors} 只实现公开接口。方法全部为抽象。
 *
 * @author ZIJIDELU
 */
@Internal
public interface RawFieldInvoker {

    Object get(int index, Object instance);

    void set(int index, Object instance, Object value);

    byte getByte(int index, Object instance);

    short getShort(int index, Object instance);

    int getInt(int index, Object instance);

    long getLong(int index, Object instance);

    float getFloat(int index, Object instance);

    double getDouble(int index, Object instance);

    boolean getBoolean(int index, Object instance);

    char getChar(int index, Object instance);

    void setByte(int index, Object instance, byte value);

    void setShort(int index, Object instance, short value);

    void setInt(int index, Object instance, int value);

    void setLong(int index, Object instance, long value);

    void setFloat(int index, Object instance, float value);

    void setDouble(int index, Object instance, double value);

    void setBoolean(int index, Object instance, boolean value);

    void setChar(int index, Object instance, char value);
}
