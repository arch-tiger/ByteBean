package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 H：空字段实体，不含任何实例字段（仅含一个 static 字段）。
 * <p>
 * static 字段不进入索引空间，因此本类无可访问字段：
 * 工厂 {@code FieldInvokerFactory.of} 与字节码访问器 {@code FieldByteCodeInvoker.of}
 * 对本类返回 null（FT-043）；Handle 访问器 {@code FieldVarHandleInvoker.of}
 * 可创建 0 字段实例，任意索引访问抛异常（EB-051）。
 * 构造器声明为 public，供跨包测试类实例化。
 */
public class EmptyFieldEntity {

    /** 唯一字段为 static，属于类而非实例，不进入索引空间 */
    static int onlyStatic;

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public EmptyFieldEntity() {
    }
}
