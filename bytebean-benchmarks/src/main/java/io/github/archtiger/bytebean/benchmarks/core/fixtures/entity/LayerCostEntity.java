package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 分层开销基准用的多字段实体：3 个 int 字段 + 1 个引用字段，并提供 getter / setter。
 * <p>
 * 字段数大于 1 使生成的字段访问器走 tableswitch 分派，用于与单字段实体对照。
 *
 * @author ByteBean Dev
 */
public class LayerCostEntity {

    public int first;
    public int value;
    public int last;
    public Object ref;

    /**
     * 读取 int 属性。
     *
     * @return 属性值
     */
    public int getValue() {
        return value;
    }

    /**
     * 写入 int 属性。
     *
     * @param value 属性值
     */
    public void setValue(int value) {
        this.value = value;
    }

    /**
     * 读取引用属性。
     *
     * @return 属性值
     */
    public Object getRef() {
        return ref;
    }

    /**
     * 写入引用属性。
     *
     * @param ref 属性值
     */
    public void setRef(Object ref) {
        this.ref = ref;
    }
}
