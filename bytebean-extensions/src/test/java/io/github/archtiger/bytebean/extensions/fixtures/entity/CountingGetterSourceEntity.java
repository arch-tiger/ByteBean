package io.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 记录 getter 调用次数，用于验证「未命中 converter 时不调用来源 getter」。
 *
 * @author ZIJIDELU
 */
public class CountingGetterSourceEntity {

    private String value;

    private int reads;

    public String getValue() {
        reads++;
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public int getReads() {
        return reads;
    }
}
