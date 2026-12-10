package io.github.archtiger.bytebean.core.fixtures.constructor;

import lombok.Getter;

/**
 * 夹具 A：全类型构造器实体，覆盖无参、8 种基本类型单参、两种引用类型单参，
 * 以及 2 / 3 / 4 / 8 参组合。构造器按源码声明顺序排列，用于索引分配与声明顺序校验。
 */
@Getter
public class ConstructorAllTypesEntity {

    private int intValue;
    private long longValue;
    private float floatValue;
    private double doubleValue;
    private boolean booleanValue;
    private byte byteValue;
    private short shortValue;
    private char charValue;
    private String stringValue;
    private Integer integerValue;

    public ConstructorAllTypesEntity() {
    }

    public ConstructorAllTypesEntity(int intValue) {
        this.intValue = intValue;
    }

    public ConstructorAllTypesEntity(long longValue) {
        this.longValue = longValue;
    }

    public ConstructorAllTypesEntity(float floatValue) {
        this.floatValue = floatValue;
    }

    public ConstructorAllTypesEntity(double doubleValue) {
        this.doubleValue = doubleValue;
    }

    public ConstructorAllTypesEntity(boolean booleanValue) {
        this.booleanValue = booleanValue;
    }

    public ConstructorAllTypesEntity(byte byteValue) {
        this.byteValue = byteValue;
    }

    public ConstructorAllTypesEntity(short shortValue) {
        this.shortValue = shortValue;
    }

    public ConstructorAllTypesEntity(char charValue) {
        this.charValue = charValue;
    }

    public ConstructorAllTypesEntity(String stringValue) {
        this.stringValue = stringValue;
    }

    public ConstructorAllTypesEntity(Integer integerValue) {
        this.integerValue = integerValue;
    }

    public ConstructorAllTypesEntity(int intValue, long longValue) {
        this.intValue = intValue;
        this.longValue = longValue;
    }

    public ConstructorAllTypesEntity(int intValue, String stringValue) {
        this.intValue = intValue;
        this.stringValue = stringValue;
    }

    public ConstructorAllTypesEntity(String stringValue, int intValue) {
        this.stringValue = stringValue;
        this.intValue = intValue;
    }

    public ConstructorAllTypesEntity(int intValue, long longValue, double doubleValue) {
        this.intValue = intValue;
        this.longValue = longValue;
        this.doubleValue = doubleValue;
    }

    public ConstructorAllTypesEntity(byte byteValue, short shortValue, int intValue, long longValue) {
        this.byteValue = byteValue;
        this.shortValue = shortValue;
        this.intValue = intValue;
        this.longValue = longValue;
    }

    public ConstructorAllTypesEntity(float floatValue, double doubleValue, boolean booleanValue, char charValue) {
        this.floatValue = floatValue;
        this.doubleValue = doubleValue;
        this.booleanValue = booleanValue;
        this.charValue = charValue;
    }

    public ConstructorAllTypesEntity(byte byteValue, short shortValue, int intValue, long longValue,
                                     float floatValue, double doubleValue, boolean booleanValue, char charValue) {
        this.byteValue = byteValue;
        this.shortValue = shortValue;
        this.intValue = intValue;
        this.longValue = longValue;
        this.floatValue = floatValue;
        this.doubleValue = doubleValue;
        this.booleanValue = booleanValue;
        this.charValue = charValue;
    }
}
