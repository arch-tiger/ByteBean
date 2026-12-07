package com.github.archtiger.bytebean.extensions.copier.internal.model;

import com.github.archtiger.bytebean.extensions.copier.Converter;

/**
 * 复制动作：描述「就地写」执行计划中的单个属性复制对。
 * <p>
 * 模块内部实现细节（docs/extensions/规范/BeanCopier设计规范.md 第 4 节、Converter设计规范.md），不对外承诺兼容。
 * record 字段天然 final，保证执行计划整体不可变、多线程共享安全。
 *
 * @author ZIJIDELU
 * @param originGetterIndex 来源对象 getter 的索引化 API 下标
 * @param targetSetterIndex 目标对象 setter 的索引化 API 下标
 * @param fieldName         目标字段名（来自 setter 名称反推），converter.convert 时传入用于字段级分流；无 converter 时忽略
 * @param converter         类型转换器；{@code null} 表示严格匹配快路径（无 converter），非 null 表示 converter 路径
 */
public record CopyAction(int originGetterIndex, int targetSetterIndex, String fieldName, Converter<?, ?> converter) {
}
