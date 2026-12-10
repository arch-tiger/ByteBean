package io.github.archtiger.bytebean.core.fixtures.constructor;

/**
 * 无参构造器声明在非首位的夹具：用于验证 {@code newInstance()} 按构造器本身定位，而不是索引 0。
 *
 * @author ZIJIDELU
 */
public class ConstructorNoArgNotFirstEntity {

    /** 是否由无参构造器创建：由两个构造器分别写入，构造完成后不再变更 */
    public final boolean noArgUsed;

    /**
     * 声明在首位的单参构造器，占据索引 0。
     *
     * @param value 占位参数，不参与状态
     */
    public ConstructorNoArgNotFirstEntity(int value) {
        this.noArgUsed = false;
    }

    /**
     * 无参构造器，声明在单参构造器之后，索引为 1。
     */
    public ConstructorNoArgNotFirstEntity() {
        this.noArgUsed = true;
    }
}
