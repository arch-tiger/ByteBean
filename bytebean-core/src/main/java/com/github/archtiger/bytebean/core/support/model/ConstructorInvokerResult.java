package com.github.archtiger.bytebean.core.support.model;

import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;

/**
 * 构造器访问器生成结果。
 *
 * @param constructorInvokerClass 构造器访问器类，失败时为 null
 * @param ok 是否生成成功
 * @author ZIJIDELU
 */
public record ConstructorInvokerResult(
        Class<? extends ConstructorInvoker> constructorInvokerClass,
        boolean ok
) {
    private static final ConstructorInvokerResult FAIL = new ConstructorInvokerResult(null, false);

    /**
     * 返回失败的生成结果。
     *
     * @return 失败结果
     */
    public static ConstructorInvokerResult fail() {
        return FAIL;
    }

    /**
     * 创建成功的生成结果。
     *
     * @param constructorInvokerClass 生成的构造器访问器类
     * @return 成功结果
     */
    public static ConstructorInvokerResult success(Class<? extends ConstructorInvoker> constructorInvokerClass) {
        return new ConstructorInvokerResult(constructorInvokerClass, true);
    }
}
