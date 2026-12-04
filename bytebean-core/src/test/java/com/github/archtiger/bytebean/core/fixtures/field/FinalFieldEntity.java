package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 E：final 字段实体，含一个 final int 字段（初值 100）与一个普通 int 字段。
 * <p>
 * 用例 FT-024 / FT-025 / FT-026 / FT-027 以 {@code finalField} 验证
 * 「final 可读不可写」：getter 索引有效且读得初值 100，setter 索引为 -1，
 * 运行时用 getter 索引写入抛 {@code IllegalArgumentException}。
 * 构造器声明为 public，供跨包测试类实例化。
 */
public class FinalFieldEntity {

    /** final 字段，只读不可写，初值 100 */
    final int finalField = 100;

    /** 普通可写字段，与 final 字段形成对照 */
    int normalField;

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public FinalFieldEntity() {
    }
}
