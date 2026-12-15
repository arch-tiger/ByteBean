package io.github.archtiger.bytebean.core.fixtures.method;

import java.util.HashMap;

/**
 * 继承 JDK 未开放模块中公开类的夹具：验证 publicLookup 回退可调用继承的 public 方法。
 */
public class HashMapChildMethodEntity extends HashMap<String, String> {

    /** 当前类 public 方法。 */
    public String ownTag() {
        return "own-tag";
    }
}
