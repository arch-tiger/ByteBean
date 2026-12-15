package io.github.archtiger.bytebean.core.fixtures.method;

/**
 * 子类夹具：继承父类零参 int 方法并声明当前类方法，使父类方法的统一索引与局部索引不同。
 */
public class PrimitiveZeroArgChildEntity extends PrimitiveZeroArgParentEntity {

    /** 当前类方法，占据统一索引 0，令父类方法统一索引从 1 开始。 */
    public String childMarker() {
        return "child-marker";
    }
}
