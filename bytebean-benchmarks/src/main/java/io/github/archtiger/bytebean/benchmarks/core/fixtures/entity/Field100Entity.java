package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

import lombok.Data;
import lombok.Getter;
import lombok.Setter;

/**
 * 100 字段实体基准夹具（JMH 用例 PF-001 / PF-002，规模 N = 100）。
 * <p>
 * 声明 100 个 public {@code Integer} 字段 field1~field100 与同名 getter / setter，
 * 另含五参数 setter setFiveFields / setFiveFields_1_5 供多参数方法基准使用。
 * 字段为 public，便于基准以 VarHandle 与反射直读；本类只含隐式无参构造器。
 */
@Data
public class Field100Entity {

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

    public Integer field51;

    public Integer field52;

    public Integer field53;

    public Integer field54;

    public Integer field55;

    public Integer field56;

    public Integer field57;

    public Integer field58;

    public Integer field59;

    public Integer field60;

    public Integer field61;

    public Integer field62;

    public Integer field63;

    public Integer field64;

    public Integer field65;

    public Integer field66;

    public Integer field67;

    public Integer field68;

    public Integer field69;

    public Integer field70;

    public Integer field71;

    public Integer field72;

    public Integer field73;

    public Integer field74;

    public Integer field75;

    public Integer field76;

    public Integer field77;

    public Integer field78;

    public Integer field79;

    public Integer field80;

    public Integer field81;

    public Integer field82;

    public Integer field83;

    public Integer field84;

    public Integer field85;

    public Integer field86;

    public Integer field87;

    public Integer field88;

    public Integer field89;

    public Integer field90;

    public Integer field91;

    public Integer field92;

    public Integer field93;

    public Integer field94;

    public Integer field95;

    public Integer field96;

    public Integer field97;

    public Integer field98;

    public Integer field99;

    public Integer field100;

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
