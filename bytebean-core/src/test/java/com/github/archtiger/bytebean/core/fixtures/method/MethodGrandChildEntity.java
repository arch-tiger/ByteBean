package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 夹具 M：三层继承链末端，沿用中层对父类同签名方法的覆写。
 */
public class MethodGrandChildEntity extends MethodChildEntity {

    /**
     * 再派生类自身声明的实例方法。
     *
     * @return 固定标识
     */
    public String grandChildPublic() {
        return "grand-child-public";
    }
}
