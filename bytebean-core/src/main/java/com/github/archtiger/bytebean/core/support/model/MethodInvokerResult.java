package com.github.archtiger.bytebean.core.support.model;

import com.github.archtiger.bytebean.core.invoker.method.MethodInvoker;

/**
 * 方法访问器生成结果。
 *
 * @param methodInvokerClass 方法访问器类，失败时为 null
 * @param ok 是否生成成功
 * @author ZIJIDELU
 */
public record MethodInvokerResult(
        Class<? extends MethodInvoker> methodInvokerClass,
        boolean ok
) {
    private static final MethodInvokerResult FAIL = new MethodInvokerResult(null, false);

    /**
     * 返回失败的生成结果。
     *
     * @return 失败结果
     */
    public static MethodInvokerResult fail() {
        return FAIL;
    }

    /**
     * 创建成功的生成结果。
     *
     * @param methodInvokerClass 生成的方法访问器类
     * @return 成功结果
     */
    public static MethodInvokerResult success(Class<? extends MethodInvoker> methodInvokerClass) {
        return new MethodInvokerResult(methodInvokerClass, true);
    }
}
