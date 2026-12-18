package io.github.archtiger.bytebean.core.fixtures.method;

import java.util.ArrayList;

/**
 * 继承 JDK 未开放模块中公开类的夹具：自身方法走字节码，继承的 public 方法优先走 public 模式字节码，失败才回退 publicLookup 句柄。
 */
public class ArrayListChildMethodEntity extends ArrayList<String> {

    /** 当前类字段，用于验证字段索引只收录子类自身可访问字段。 */
    public int ownValue = 3;

    /** 当前类 public 方法。 */
    public int ownValue() {
        return ownValue;
    }
}
