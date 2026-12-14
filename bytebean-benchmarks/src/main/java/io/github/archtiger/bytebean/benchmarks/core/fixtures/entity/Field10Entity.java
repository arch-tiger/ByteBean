package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

import lombok.Data;

/**
 * 10 字段实体基准夹具（JMH 用例 PF-001 / PF-002，规模 N = 10）。
 * <p>
 * 声明 10 个 public {@code Integer} 字段 field1~field10 与同名 getter / setter，
 * 另含五参数 setter setFiveFields / setFiveFields_1_5 供多参数方法基准使用。
 * 字段为 public，便于基准以 VarHandle 与反射直读；本类只含隐式无参构造器。
 */
@Data
public class Field10Entity {

    public Integer field1;

    public Integer field2;

    public Integer field3;

    public Integer field4;

    public Integer field5;

    /** int 字段，覆盖 ByteBean 基本类型特化访问路径。 */
    public int primitiveField5;

    public Integer field6;

    public Integer field7;

    public Integer field8;

    public Integer field9;

    public Integer field10;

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
