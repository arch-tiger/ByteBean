package io.github.archtiger.bytebean.benchmarks.extensions.fixtures.entity;

import lombok.Data;

/**
 * 类型化入口复制基准夹具（JMH 用例 PF-015，规模 10）。
 * <p>
 * 同时含基本类型与引用类型属性，来源与目标共用本类：基本类型属性在无 registry 时走类型化定长入口，
 * 非空 registry 时强制走 Object 路径，用于对照同一复制路径的入口形态成本。
 */
@Data
public class CopierTyped10Entity {

    private int intA;
    private int intB;
    private int intC;
    private long longA;
    private boolean booleanA;
    private double doubleA;
    private String textA;
    private Integer boxedA;
    private String textB;
    private Integer boxedB;
}
