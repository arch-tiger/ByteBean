package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

import lombok.Data;

/**
 * 50 字段实体基准夹具（JMH 用例 PF-001 / PF-002，规模 N = 50）。
 * <p>
 * 声明 50 个 public {@code Integer} 字段 field1~field50 与同名 getter / setter，
 * 另含五参数 setter setFiveFields / setFiveFields_1_5 供多参数方法基准使用。
 * 字段为 public，便于基准以 VarHandle 与反射直读；本类只含隐式无参构造器。
 */
@Data
public class Field50Entity {

    public Integer field1;

    public Integer field2;

    public Integer field3;

    public Integer field4;

    public Integer field5;

    /** 基本类型 int 字段，配合 PF-001-09 ~ PF-001-12 基准覆盖 ByteBean 特化路径。 */
    public int primitiveField5;

    public Integer field6;

    public Integer field7;

    public Integer field8;

    public Integer field9;

    public Integer field10;

    public Integer field11;

    public Integer field12;

    public Integer field13;

    public Integer field14;

    public Integer field15;

    public Integer field16;

    public Integer field17;

    public Integer field18;

    public Integer field19;

    public Integer field20;

    public Integer field21;

    public Integer field22;

    public Integer field23;

    public Integer field24;

    public Integer field25;

    public Integer field26;

    public Integer field27;

    public Integer field28;

    public Integer field29;

    public Integer field30;

    public Integer field31;

    public Integer field32;

    public Integer field33;

    public Integer field34;

    public Integer field35;

    public Integer field36;

    public Integer field37;

    public Integer field38;

    public Integer field39;

    public Integer field40;

    public Integer field41;

    public Integer field42;

    public Integer field43;

    public Integer field44;

    public Integer field45;

    public Integer field46;

    public Integer field47;

    public Integer field48;

    public Integer field49;

    public Integer field50;

    public void setFiveFields(Integer f1, Integer f2, Integer f3, Integer f4, Integer f5) {
        this.field1 = f1;
        this.field2 = f2;
        this.field3 = f3;
        this.field4 = f4;
        this.field5 = f5;
    }

    public void setFiveFields_1_5(Integer f1, Integer f2, Integer f3, Integer f4, Integer f5) {
        this.field1 = f1;
        this.field2 = f2;
        this.field3 = f3;
        this.field4 = f4;
        this.field5 = f5;
    }
}
