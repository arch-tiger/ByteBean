package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 抽象夹具 E：覆盖 final / abstract / native 修饰符。
 */
public abstract class ModifierMethodEntity {

    /** final 实例方法，可索引可调用。 */
    public final String finalMethod() {
        return "final";
    }

    /** 抽象方法，进入索引并在具体子类实例上分派。 */
    public abstract String abstractMethod();

    /** native 方法只验证可索引，不要求调用成功。 */
    public native void nativeMethod();
}
