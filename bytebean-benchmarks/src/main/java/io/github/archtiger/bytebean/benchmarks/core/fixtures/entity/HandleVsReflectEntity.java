package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * JDK 访问机制横向对照（反射 / VarHandle / MethodHandle）用的实体。
 * <p>
 * 含 private 的 int / long / Object 字段、对应 getter / setter、零参与一参方法、无参与一参构造器。
 * 私有字段无法跨类直读，故理论下界经类内 public 桥接方法 {@code directReadXxx} / {@code directWriteXxx}
 * 读写同一字段；这些方法为静态绑定且可内联，等价于字段直读。
 *
 * @author ByteBean Dev
 */
public class HandleVsReflectEntity {

    private int intValue;
    private long longValue;
    private Object refValue;

    /** 无参构造器。 */
    public HandleVsReflectEntity() {
    }

    /**
     * 一参构造器。
     *
     * @param intValue 初始 int 值
     */
    public HandleVsReflectEntity(int intValue) {
        this.intValue = intValue;
    }

    /**
     * 类内直读 int 字段，作理论下界。
     *
     * @return 字段值
     */
    public int directReadInt() {
        return intValue;
    }

    /**
     * 类内直读 long 字段，作理论下界。
     *
     * @return 字段值
     */
    public long directReadLong() {
        return longValue;
    }

    /**
     * 类内直读引用字段，作理论下界。
     *
     * @return 字段值
     */
    public Object directReadRef() {
        return refValue;
    }

    /**
     * 类内直写 int 字段，作理论下界。
     *
     * @param value 写入值
     */
    public void directWriteInt(int value) {
        this.intValue = value;
    }

    /**
     * 类内直写 long 字段，作理论下界。
     *
     * @param value 写入值
     */
    public void directWriteLong(long value) {
        this.longValue = value;
    }

    /**
     * 类内直写引用字段，作理论下界。
     *
     * @param value 写入值
     */
    public void directWriteRef(Object value) {
        this.refValue = value;
    }

    /**
     * 读取 int 属性。
     *
     * @return 属性值
     */
    public int getIntValue() {
        return intValue;
    }

    /**
     * 写入 int 属性。
     *
     * @param intValue 属性值
     */
    public void setIntValue(int intValue) {
        this.intValue = intValue;
    }

    /**
     * 读取 long 属性。
     *
     * @return 属性值
     */
    public long getLongValue() {
        return longValue;
    }

    /**
     * 写入 long 属性。
     *
     * @param longValue 属性值
     */
    public void setLongValue(long longValue) {
        this.longValue = longValue;
    }

    /**
     * 读取引用属性。
     *
     * @return 属性值
     */
    public Object getRefValue() {
        return refValue;
    }

    /**
     * 写入引用属性。
     *
     * @param refValue 属性值
     */
    public void setRefValue(Object refValue) {
        this.refValue = refValue;
    }

    /**
     * 零参方法。
     *
     * @return 字段值加一
     */
    public int zeroArg() {
        return intValue + 1;
    }

    /**
     * 一参方法。
     *
     * @param delta 增量
     * @return 字段值与增量之和
     */
    public int oneArg(int delta) {
        return intValue + delta;
    }
}
