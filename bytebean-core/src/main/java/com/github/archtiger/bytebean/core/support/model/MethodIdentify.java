package com.github.archtiger.bytebean.core.support.model;

import java.lang.reflect.Method;

/**
 * 方法唯一标识
 *
 * @param access 方法访问元数据
 * @param index  方法索引
 * @author ZIJIDELU
 */
public record MethodIdentify(
        MethodAccess access,
        int index
) {

    /**
     * 获取底层反射方法，兼容原有调用方。
     *
     * @return 反射方法
     */
    public Method method() {
        return access.method();
    }
}
