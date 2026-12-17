package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 字段访问与方法访问同实体对照夹具（JMH 用例 PF-020）。
 * <p>
 * 同一对象上同时提供 public 字段、Object 返回 getter/setter 与 int 返回 getter/int 参 setter，
 * 使字段访问器与方法访问器指向同一份状态，避免不同夹具带来的缓存与布局差异。
 */
public class FieldMethodParityEntity {

    /** 直接字段读写下界用的 int 字段。 */
    public int intValue;

    /** 直接字段读写下界用的引用字段。 */
    public Object refValue;

    /**
     * 读取 int 字段。
     *
     * @return 当前字段值
     */
    public int getIntValue() {
        return intValue;
    }

    /**
     * 写入 int 字段。
     *
     * @param intValue 写入值
     */
    public void setIntValue(int intValue) {
        this.intValue = intValue;
    }

    /**
     * 读取引用字段。
     *
     * @return 当前字段值
     */
    public Object getRefValue() {
        return refValue;
    }

    /**
     * 写入引用字段。
     *
     * @param refValue 写入值
     */
    public void setRefValue(Object refValue) {
        this.refValue = refValue;
    }
}
