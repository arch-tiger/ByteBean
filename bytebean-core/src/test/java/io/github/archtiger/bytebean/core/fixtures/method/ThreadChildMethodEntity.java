package io.github.archtiger.bytebean.core.fixtures.method;

/**
 * 继承 JDK 未开放模块中公开类的夹具：验证继承的 public 方法（含 final 方法）经 publicLookup 回退可用。
 */
public class ThreadChildMethodEntity extends Thread {

    /** 当前类 public 方法。 */
    public String ownLabel() {
        return "own-label";
    }
}
