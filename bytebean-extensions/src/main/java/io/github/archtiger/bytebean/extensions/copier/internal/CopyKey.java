package io.github.archtiger.bytebean.extensions.copier.internal;

import io.github.archtiger.bytebean.core.Internal;

/**
 * 复制键：唯一标识一对来源类与目标类的复制计划，作为复制函数缓存键。
 * <p>
 * 模块内部实现细节（docs/extensions/规范/ai-BeanCopier设计规范.md 第 2 节），不对外承诺兼容。
 * 记录按两个 Class 的值相等比较，同一类型对新建的键可命中既有计划；计划缓存为强键 + 弱值，
 * 键随值回收后的缓存清理一并移除。
 *
 * @author ZIJIDELU
 * @param originClass 来源对象类
 * @param targetClass 目标对象类
 */
@Internal
public record CopyKey(Class<?> originClass, Class<?> targetClass) {
}
