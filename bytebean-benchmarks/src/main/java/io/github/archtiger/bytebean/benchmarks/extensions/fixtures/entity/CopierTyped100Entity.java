package io.github.archtiger.bytebean.benchmarks.extensions.fixtures.entity;

import lombok.Data;

/**
 * 类型化入口复制基准夹具（JMH 用例 PF-015，规模 100）。
 * <p>
 * 25 个 int、10 个 long、10 个 boolean、5 个 double 与 50 个引用类型属性，
 * 来源与目标共用本类，用于按属性数放大型化入口与 Object 路径的差值。
 */
@Data
public class CopierTyped100Entity {

    private int int0;
    private int int1;
    private int int2;
    private int int3;
    private int int4;
    private int int5;
    private int int6;
    private int int7;
    private int int8;
    private int int9;
    private int int10;
    private int int11;
    private int int12;
    private int int13;
    private int int14;
    private int int15;
    private int int16;
    private int int17;
    private int int18;
    private int int19;
    private int int20;
    private int int21;
    private int int22;
    private int int23;
    private int int24;

    private long long0;
    private long long1;
    private long long2;
    private long long3;
    private long long4;
    private long long5;
    private long long6;
    private long long7;
    private long long8;
    private long long9;

    private boolean boolean0;
    private boolean boolean1;
    private boolean boolean2;
    private boolean boolean3;
    private boolean boolean4;
    private boolean boolean5;
    private boolean boolean6;
    private boolean boolean7;
    private boolean boolean8;
    private boolean boolean9;

    private double double0;
    private double double1;
    private double double2;
    private double double3;
    private double double4;

    private String text0;
    private String text1;
    private String text2;
    private String text3;
    private String text4;
    private String text5;
    private String text6;
    private String text7;
    private String text8;
    private String text9;
    private String text10;
    private String text11;
    private String text12;
    private String text13;
    private String text14;
    private String text15;
    private String text16;
    private String text17;
    private String text18;
    private String text19;
    private String text20;
    private String text21;
    private String text22;
    private String text23;
    private String text24;

    private Integer boxed0;
    private Integer boxed1;
    private Integer boxed2;
    private Integer boxed3;
    private Integer boxed4;
    private Integer boxed5;
    private Integer boxed6;
    private Integer boxed7;
    private Integer boxed8;
    private Integer boxed9;
    private Integer boxed10;
    private Integer boxed11;
    private Integer boxed12;
    private Integer boxed13;
    private Integer boxed14;
    private Integer boxed15;
    private Integer boxed16;
    private Integer boxed17;
    private Integer boxed18;
    private Integer boxed19;
    private Integer boxed20;
    private Integer boxed21;
    private Integer boxed22;
    private Integer boxed23;
    private Integer boxed24;
}
