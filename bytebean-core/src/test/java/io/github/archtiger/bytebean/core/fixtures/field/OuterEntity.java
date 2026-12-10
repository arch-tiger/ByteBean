package io.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 G：外部类，含非静态内部类 {@link InnerEntity}。
 * <p>
 * 非静态内部类的实例隐含编译器生成的 synthetic final 字段 {@code this$0}；
 * 用例 FT-022 以该字段验证「synthetic 入索引且 final 只读」：getter 索引有效、setter 索引为 -1。
 * {@link InnerEntity} 另含普通实例字段 {@code x}；EB-055 据此验证索引空间含 this$0 与 x、
 * 两者各占一项，越界索引按约定拦截。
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
     * 非静态内部类：实例隐含 synthetic final 字段 {@code this$0}（入索引但只读），
     * 另含普通实例字段 {@code x}（可读写）。
     */
    public class InnerEntity {

        /** 普通实例字段，保证内部类存在可访问字段 */
        int x;
    }
}
