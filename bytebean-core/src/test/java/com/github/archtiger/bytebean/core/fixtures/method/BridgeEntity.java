package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 夹具 K：实现本地泛型接口，编译器生成 apply(Object) 桥接方法。
 * <p>
 * 接口由本模块声明，避免反射 ::privateLookupIn 访问 JDK 模块中的接口方法时被模块系统拒绝。
 */
public class BridgeEntity implements BridgeFunction<String, Integer> {

    @Override
    public Integer apply(String value) {
        return value.length();
    }
}

/**
 * 本地泛型函数接口，仅为夹具 K 生成桥接方法。
 *
 * @param <T> 入参类型
 * @param <R> 返回类型
 */
interface BridgeFunction<T, R> {

    /**
     * 对入参求值。
     *
     * @param value 入参
     * @return 求值结果
     */
    R apply(T value);
}
