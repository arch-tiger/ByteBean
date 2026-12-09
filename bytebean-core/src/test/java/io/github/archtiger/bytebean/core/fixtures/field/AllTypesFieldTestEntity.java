package io.github.archtiger.bytebean.core.fixtures.field;

import lombok.Getter;
import lombok.Setter;

/**
 * 夹具 A：全类型字段测试实体（字段全部为包私有，对应 README「字段访问范围」当前类包私有行）。
 * <p>
 * 用例文档 {@code docs/core/测试用例/FieldInvoker测试用例.md} 规定：本夹具承载「当前类包私有可读可写」
 * 用例（FT-010），字段必须保持包私有；8 种基本类型 + String、Integer 两个引用类型共 10 个。
 * 索引空间按「类型描述符 → 字段名」分配为：byteField、charField、doubleField、floatField、
 * intField、longField、integerField、stringField、shortField、booleanField。
 * <p>
 * 夹具位于独立 fixtures 包，构造器与 getter/setter 声明为 public，
 * 供跨包测试类实例化与直接观察底层字段值。
 */
@Setter
@Getter
public class AllTypesFieldTestEntity {
    // Getter 和 Setter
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

}
