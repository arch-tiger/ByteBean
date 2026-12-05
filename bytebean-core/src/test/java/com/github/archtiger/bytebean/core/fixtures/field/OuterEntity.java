package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 G：外部类，含非静态内部类 {@link InnerEntity}。
 * <p>
 * 非静态内部类的实例隐含编译器生成的 synthetic final 字段 {@code this$0}；
 * 用例 FT-022 以该字段验证「synthetic 不进入索引、不参与读写」：getter / setter 索引均为 -1。
 * {@link InnerEntity} 另含唯一普通实例字段 {@code x}，保证内部类有可访问字段、
 * 工厂可创建访问器（否则 FT-022 无法执行，见 FT-043）；EB-055 据此验证排除 synthetic 后
 * 索引空间恰为 {@code {0}}、无空洞。
 * 本类自身声明 {@code outerField}，并需可跨包实例化以创建内部类实例。
 */
public class OuterEntity {

    /** 外部类普通实例字段 */
    int outerField;

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化
     * （内部类实例化依赖外部类实例：{@code new OuterEntity().new InnerEntity()}）。
     */
    public OuterEntity() {
    }

    /**
     * 非静态内部类：实例隐含 synthetic final 字段 {@code this$0}（不进入索引），
     * 另含唯一普通实例字段 {@code x}（进入索引空间，保证工厂可创建访问器）。
     */
    public class InnerEntity {

        /** 普通实例字段，保证内部类存在可访问字段 */
        int x;
    }
}
