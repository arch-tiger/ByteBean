package com.github.archtiger.bytebean.core.fixtures.constructor;

/**
 * 夹具 C（父类半）：父类声明全部权限的构造器，用于 FT-016 验证
 * 「构造器不继承，父类构造器一律不参与」的 README 规则。
 * <p>
 * 父类独有构造器的参数类型（int / long / boolean）在子类上查询必须返回 -1；
 * String 构造器与子类声明重名，但构造器不继承，子类只索引自身声明。
 */
public class ConstructorParentEntity {

    /** 记录父类构造器收到的参数值。 */
    private final Object marker;

    /**
     * public 构造器（父类独有，参数类型 int）。
     *
     * @param marker 传入值
     */
    public ConstructorParentEntity(int marker) {
        this.marker = marker;
    }

    /**
     * protected 构造器（父类独有，参数类型 long）。
     *
     * @param marker 传入值
     */
    protected ConstructorParentEntity(long marker) {
        this.marker = marker;
    }

    /**
     * 包私有构造器（父类独有，参数类型 String），供同包子类 super 调用。
     *
     * @param marker 传入值
     */
    ConstructorParentEntity(String marker) {
        this.marker = marker;
    }

    /**
     * private 构造器（父类独有，参数类型 boolean），不可被子类 super 调用，
     * 仅用于验证 private 权限也不入子类索引。
     *
     * @param marker 传入值
     */
    private ConstructorParentEntity(boolean marker) {
        this.marker = marker;
    }

    /**
     * 读取父类构造器收到的参数值。
     *
     * @return 构造时传入的值
     */
    public Object getMarker() {
        return marker;
    }
}
