package com.github.archtiger.bytebean.core.fixtures.constructor;

/**
 * 夹具 E：外部类，含非静态内部类 {@link ConstructorInnerEntity}。
 * <p>
 * 非静态内部类的构造器由编译器在首参插入外部实例引用，反射参数列表为
 * {@code (ConstructorOuterEntity, int)}；按操作规则该构造器被排除，
 * 目标类索引空间为空，FT-012 / FT-014 / EB-018 据此断言空 Holder 与查询返回 -1。
 */
public class ConstructorOuterEntity {

    /** 外部类构造器收到的参数值，供断言外部实例正常创建。 */
    private final int outerValue;

    /**
     * 外部类构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化
     * （内部类实例化依赖外部实例：{@code new ConstructorOuterEntity(1).new ConstructorInnerEntity(2)}）。
     *
     * @param outerValue 传入值
     */
    public ConstructorOuterEntity(int outerValue) {
        this.outerValue = outerValue;
    }

    /**
     * 读取外部类构造器收到的参数值。
     *
     * @return 构造时传入的值
     */
    public int getOuterValue() {
        return outerValue;
    }

    /**
     * 非静态内部类：构造器源码声明为 {@code (int)}，
     * 编译后实际参数列表为 {@code (ConstructorOuterEntity, int)}（首参为外部实例）。
     */
    public class ConstructorInnerEntity {

        /** 内部类构造器收到的参数值（不含编译器插入的外部实例首参）。 */
        private final int innerValue;

        /**
         * 内部类构造器：反射视角参数为 {@code (ConstructorOuterEntity, int)}，
         * 首参为外部实例时按硬约束排除，不进入索引。
         *
         * @param innerValue 传入值
         */
        public ConstructorInnerEntity(int innerValue) {
            this.innerValue = innerValue;
        }

        /**
         * 读取内部类构造器收到的参数值。
         *
         * @return 构造时传入的值
         */
        public int getInnerValue() {
            return innerValue;
        }
    }
}
