package com.github.archtiger.bytebean.core.support.model;

import com.github.archtiger.bytebean.core.invoker.field.FieldInvoker;

/**
 * 字段访问器生成结果。
 *
 * @param fieldInvokerClass 字段访问器类，失败时为 null
 * @param ok 是否生成成功
 * @author ZIJIDELU
 */
public record FieldInvokerResult(
        Class<? extends FieldInvoker> fieldInvokerClass,
        boolean ok
) {
    private static final FieldInvokerResult FAIL = new FieldInvokerResult(null, false);

    /**
     * 返回失败的生成结果。
     *
     * @return 失败结果
     */
    public static FieldInvokerResult fail() {
        return FAIL;
    }

    /**
     * 创建成功的生成结果。
     *
     * @param fieldInvokerClass 生成的字段访问器类
     * @return 成功结果
     */
    public static FieldInvokerResult success(Class<? extends FieldInvoker> fieldInvokerClass) {
        return new FieldInvokerResult(fieldInvokerClass, true);
    }
}
