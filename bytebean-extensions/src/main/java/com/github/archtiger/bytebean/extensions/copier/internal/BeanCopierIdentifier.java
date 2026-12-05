package com.github.archtiger.bytebean.extensions.copier.internal;

/**
 * Bean 复制器标识符，唯一标识一对来源类与目标类组合，作为复制函数缓存键。
 * <p>
 * 模块内部实现细节（docs/extensions/规范/BeanCopier设计规范.md 第 2 节），不对外承诺兼容。
 * 注意：Caffeine 的 weakKeys 基于引用相等，本类型每次新建，缓存只能依赖 weakValues 回收。
 *
 * @author ZIJIDELU
 * @param originClass 来源对象类
 * @param targetClass 目标对象类
 */
public record BeanCopierIdentifier(Class<?> originClass, Class<?> targetClass) {
}
