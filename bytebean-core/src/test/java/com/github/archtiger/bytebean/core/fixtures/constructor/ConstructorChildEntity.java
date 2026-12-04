package com.github.archtiger.bytebean.core.fixtures.constructor;

/**
 * 夹具 C（子类半）：只声明自身构造器，父类构造器全部来自 {@link ConstructorParentEntity}。
 * <p>
 * 子类声明的 {@code (String)} 构造器与父类同名构造器参数列表重名，
 * 用于验证「构造器不继承」下同签名也不产生跨类路由：子类索引空间只含自身声明。
 */
public class ConstructorChildEntity extends ConstructorParentEntity {

    /** 记录子类构造器收到的参数值。 */
    private final String childMarker;

    /**
     * 子类自身声明的构造器，参数列表与父类 {@code (String)} 构造器重名；
     * super 调用父类包私有 String 构造器（同包可访问）。
     *
     * @param marker 传入值
     */
    public ConstructorChildEntity(String marker) {
        super("super-" + marker);
        this.childMarker = marker;
    }

    /**
     * 读取子类构造器收到的参数值。
     *
     * @return 构造时传入的值
     */
    public String getChildMarker() {
        return childMarker;
    }
}
