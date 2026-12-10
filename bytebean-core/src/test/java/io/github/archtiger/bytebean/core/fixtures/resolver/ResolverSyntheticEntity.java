package io.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 编译器合成成员夹具：非静态内部类提供 synthetic final 字段 {@code this$0}，
 * 泛型接口实现提供 synthetic 桥接方法，构造器保持外部实例首参。
 */
public class ResolverSyntheticEntity {

    /**
     * 供跨包测试实例化外部类，再创建内部类实例。
     */
    public ResolverSyntheticEntity() {
    }

    /**
     * 非静态内部类：含 synthetic final 字段 {@code this$0} 与普通字段 {@code x}；
     * 覆写泛型方法后由 javac 生成桥接方法 {@code compareTo(Object)}。
     */
    public class InnerEntity implements Comparable<InnerEntity> {

        /** 普通实例字段，保证目标类仍有非合成成员。 */
        int x = 1;

        /**
         * 显式构造器，javac 会为其追加外部类实例首参。
         *
         * @param x 普通字段初值
         */
        public InnerEntity(int x) {
            this.x = x;
        }

        @Override
        public int compareTo(InnerEntity other) {
            return Integer.compare(x, other.x);
        }
    }
}
