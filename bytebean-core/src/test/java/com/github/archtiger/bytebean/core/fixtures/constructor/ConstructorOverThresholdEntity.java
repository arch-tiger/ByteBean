package com.github.archtiger.bytebean.core.fixtures.constructor;

/**
 * 夹具 F：超阈值构造器实体，声明 21 个参数类型互异的单参构造器，
 * 构造器数量超过阈值 20（{@code ByteBeanConstant.CONSTRUCTOR_SHARDING_THRESHOLD_VALUE}）。
 * <p>
 * 用于 FT-024 验证「超过阈值构造器数量下调用仍成功（底层已回退 MethodHandle，
 * 但对外行为一致）」、FT-028 验证「构造器数超阈值时聚合层回退 MethodHandle 路径」。
 * <p>
 * 构造器数量恰好 21（8 个基本类型 + 8 个包装类型 + 5 个引用类型），无辅助构造器，
 * 保证「参数类型数组 → 索引」映射按类型逐一可查。
 */
public class ConstructorOverThresholdEntity {

    /** 记录构造器在 21 个单参构造器中的声明序号，用于确认索引路由到正确构造器。 */
    private final int typeOrdinal;

    /** 记录构造器收到的参数值。 */
    private final Object value;

    /**
     * 单参构造器 1/21（int，声明序号 0）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(int value) {
        this.typeOrdinal = 0;
        this.value = value;
    }

    /**
     * 单参构造器 2/21（long，声明序号 1）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(long value) {
        this.typeOrdinal = 1;
        this.value = value;
    }

    /**
     * 单参构造器 3/21（float，声明序号 2）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(float value) {
        this.typeOrdinal = 2;
        this.value = value;
    }

    /**
     * 单参构造器 4/21（double，声明序号 3）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(double value) {
        this.typeOrdinal = 3;
        this.value = value;
    }

    /**
     * 单参构造器 5/21（boolean，声明序号 4）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(boolean value) {
        this.typeOrdinal = 4;
        this.value = value;
    }

    /**
     * 单参构造器 6/21（byte，声明序号 5）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(byte value) {
        this.typeOrdinal = 5;
        this.value = value;
    }

    /**
     * 单参构造器 7/21（short，声明序号 6）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(short value) {
        this.typeOrdinal = 6;
        this.value = value;
    }

    /**
     * 单参构造器 8/21（char，声明序号 7）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(char value) {
        this.typeOrdinal = 7;
        this.value = value;
    }

    /**
     * 单参构造器 9/21（String，声明序号 8）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(String value) {
        this.typeOrdinal = 8;
        this.value = value;
    }

    /**
     * 单参构造器 10/21（Integer，声明序号 9）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(Integer value) {
        this.typeOrdinal = 9;
        this.value = value;
    }

    /**
     * 单参构造器 11/21（Long，声明序号 10）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(Long value) {
        this.typeOrdinal = 10;
        this.value = value;
    }

    /**
     * 单参构造器 12/21（Float，声明序号 11）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(Float value) {
        this.typeOrdinal = 11;
        this.value = value;
    }

    /**
     * 单参构造器 13/21（Double，声明序号 12）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(Double value) {
        this.typeOrdinal = 12;
        this.value = value;
    }

    /**
     * 单参构造器 14/21（Boolean，声明序号 13）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(Boolean value) {
        this.typeOrdinal = 13;
        this.value = value;
    }

    /**
     * 单参构造器 15/21（Byte，声明序号 14）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(Byte value) {
        this.typeOrdinal = 14;
        this.value = value;
    }

    /**
     * 单参构造器 16/21（Short，声明序号 15）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(Short value) {
        this.typeOrdinal = 15;
        this.value = value;
    }

    /**
     * 单参构造器 17/21（Character，声明序号 16）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(Character value) {
        this.typeOrdinal = 16;
        this.value = value;
    }

    /**
     * 单参构造器 18/21（Object，声明序号 17）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(Object value) {
        this.typeOrdinal = 17;
        this.value = value;
    }

    /**
     * 单参构造器 19/21（CharSequence，声明序号 18）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(CharSequence value) {
        this.typeOrdinal = 18;
        this.value = value;
    }

    /**
     * 单参构造器 20/21（StringBuilder，声明序号 19）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(StringBuilder value) {
        this.typeOrdinal = 19;
        this.value = value;
    }

    /**
     * 单参构造器 21/21（java.util.List，声明序号 20）。
     *
     * @param value 传入值
     */
    public ConstructorOverThresholdEntity(java.util.List<?> value) {
        this.typeOrdinal = 20;
        this.value = value;
    }

    /**
     * 读取构造器的声明序号。
     *
     * @return 0 ~ 20，与 21 个构造器的声明顺序一致
     */
    public int getTypeOrdinal() {
        return typeOrdinal;
    }

    /**
     * 读取构造器收到的参数值。
     *
     * @return 构造时传入的值
     */
    public Object getValue() {
        return value;
    }
}
