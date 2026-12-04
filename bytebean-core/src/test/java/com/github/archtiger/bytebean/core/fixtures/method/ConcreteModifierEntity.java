package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 夹具 E 的具体子类：实现抽象方法，供 FT-018 分派调用。
 */
public class ConcreteModifierEntity extends ModifierMethodEntity {

    @Override
    public String abstractMethod() {
        return "concrete-abstract";
    }
}
