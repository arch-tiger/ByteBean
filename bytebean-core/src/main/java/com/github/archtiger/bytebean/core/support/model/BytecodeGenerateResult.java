package com.github.archtiger.bytebean.core.support.model;

import org.jetbrains.annotations.Nullable;

/**
 * 字节码访问器生成结果。
 * <p>
 * 缓存本对象而非裸 Class，用 ok 显式表示生成是否成功。
 *
 * @param <T> 生成的访问器类型
 * @author archtiger
 */
public record BytecodeGenerateResult<T>(
        @Nullable T invokerClass,
        boolean ok
) {
    /**
     * 全局共享的失败结果，所有失败路径统一返回该实例。
     */
    public static final BytecodeGenerateResult<?> FAIL = new BytecodeGenerateResult<>(null, false);

    /**
     * 创建生成成功的结果。
     */
    public static <T> BytecodeGenerateResult<T> success(T invokerClass) {
        return new BytecodeGenerateResult<>(invokerClass, true);
    }
}
