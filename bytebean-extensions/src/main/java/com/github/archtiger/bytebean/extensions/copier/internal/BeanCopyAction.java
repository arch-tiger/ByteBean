package com.github.archtiger.bytebean.extensions.copier.internal;

/**
 * Bean 复制动作，描述「就地写」执行计划中的单个属性复制对。
 * <p>
 * 模块内部实现细节（docs/extensions/规范/BeanCopier设计规范.md 第 4 节），不对外承诺兼容。
 * record 字段天然 final，保证执行计划整体不可变、多线程共享安全。
 *
 * @author ZIJIDELU
 * @param originGetterIndex 来源对象 getter 的索引化 API 下标
 * @param targetSetterIndex 目标对象 setter 的索引化 API 下标
 */
public record BeanCopyAction(int originGetterIndex, int targetSetterIndex) {
}
