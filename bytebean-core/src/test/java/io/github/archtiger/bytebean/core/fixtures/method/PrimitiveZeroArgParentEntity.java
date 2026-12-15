package io.github.archtiger.bytebean.core.fixtures.method;

/**
 * 父类夹具：只声明一个零参 int 方法，使基础 invoker 的局部索引为 0。
 */
public class PrimitiveZeroArgParentEntity {

    /** 零参 int 方法，供零参定长入口的跨类路由与局部索引换算验证。 */
    public int parentIntValue() {
        return 57;
    }
}
