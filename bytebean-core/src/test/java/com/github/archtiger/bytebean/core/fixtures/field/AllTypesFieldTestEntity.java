package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 A：全类型字段测试实体（字段全部为包私有，对应操作规则「当前类包私有」行）。
 * <p>
 * 用例文档 {@code docs/core/测试用例/FieldInvoker测试用例.md} 规定：本夹具承载「当前类包私有可读可写」
 * 用例（FT-010），字段必须保持包私有；8 种基本类型 + String、Integer 两个引用类型共 10 个。
 * 索引空间按「类型描述符 → 字段名」分配为：byteField、charField、doubleField、floatField、
 * intField、longField、integerField、stringField、shortField、booleanField。
 * <p>
 * 夹具位于独立 fixtures 包，构造器与 getter/setter 声明为 public，
 * 供跨包测试类实例化与直接观察底层字段值。
 */
public class AllTypesFieldTestEntity {
    // 基本类型字段（包私有：FT-010 依赖此可见性，不得改为 public）
    byte byteField;
    short shortField;
    int intField;
    long longField;
    float floatField;
    double doubleField;
    boolean booleanField;
    char charField;

    // 引用类型字段（包私有）
    String stringField;
    Integer integerField;

    // 构造函数：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化
    public AllTypesFieldTestEntity() {
    }

    // Getter 和 Setter
    public byte getByteField() {
        return byteField;
    }

    public void setByteField(byte byteField) {
        this.byteField = byteField;
    }

    public short getShortField() {
        return shortField;
    }

    public void setShortField(short shortField) {
        this.shortField = shortField;
    }

    public int getIntField() {
        return intField;
    }

    public void setIntField(int intField) {
        this.intField = intField;
    }

    public long getLongField() {
        return longField;
    }

    public void setLongField(long longField) {
        this.longField = longField;
    }

    public float getFloatField() {
        return floatField;
    }

    public void setFloatField(float floatField) {
        this.floatField = floatField;
    }

    public double getDoubleField() {
        return doubleField;
    }

    public void setDoubleField(double doubleField) {
        this.doubleField = doubleField;
    }

    public boolean isBooleanField() {
        return booleanField;
    }

    public void setBooleanField(boolean booleanField) {
        this.booleanField = booleanField;
    }

    public char getCharField() {
        return charField;
    }

    public void setCharField(char charField) {
        this.charField = charField;
    }

    public String getStringField() {
        return stringField;
    }

    public void setStringField(String stringField) {
        this.stringField = stringField;
    }

    public Integer getIntegerField() {
        return integerField;
    }

    public void setIntegerField(Integer integerField) {
        this.integerField = integerField;
    }
}
