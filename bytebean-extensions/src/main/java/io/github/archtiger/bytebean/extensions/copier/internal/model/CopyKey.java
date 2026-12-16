package io.github.archtiger.bytebean.extensions.copier.internal.model;

/**
 * 复制键：唯一标识一对来源类与目标类的复制计划，作为复制函数缓存键。
 * <p>
 * 模块内部实现细节（docs/extensions/规范/ai-BeanCopier设计规范.md 第 2 节），不对外承诺兼容。
 * 注意：Caffeine 的 weakKeys 基于引用相等，本类型每次新建，因此单层计划缓存只保证
 * 同一键实例命中，不保证同一类型对的后续调用命中；缓存不持有 Class 强引用。
 *
 * @author ZIJIDELU
 * @param originClass 来源对象类
 * @param targetClass 目标对象类
 */
public record CopyKey(Class<?> originClass, Class<?> targetClass) {
}
