package io.github.archtiger.bytebean.copier.internal;

/**
 * 复制解析输入：承载一对来源类与目标类，供计划解析使用，不进入缓存键。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 * @param originClass 来源对象类
 * @param targetClass 目标对象类
 */
public record CopyKey(Class<?> originClass, Class<?> targetClass) {
}
