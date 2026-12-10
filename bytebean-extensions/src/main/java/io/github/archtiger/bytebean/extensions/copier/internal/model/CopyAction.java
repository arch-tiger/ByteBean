package io.github.archtiger.bytebean.extensions.copier.internal.model;

import io.github.archtiger.bytebean.extensions.copier.ConverterRegistry;

/**
 * 复制动作：描述「就地写」执行计划中的单个属性复制对。
 * <p>
 * 模块内部实现细节（docs/extensions/规范/ai-BeanCopier设计规范.md 第 4 节），不对外承诺兼容。
 * record 字段天然 final，保证执行计划整体不可变、多线程共享安全。
 * <p>
 * 类型元数据（{@code getterReturnType}、{@code setterParamType}）用于执行期
 * 对 {@link ConverterRegistry}
 * 做 (fromType → toType) 查表，是宽松配对（允许类型 mismatch）后执行期是否能被 converter 救回的唯一依据。
 *
 * @param originGetterIndex 来源对象 getter 的索引化 API 下标
 * @param targetSetterIndex 目标对象 setter 的索引化 API 下标
 * @param getterReturnType  getter 返回类型，用于执行期 converter 查表的 fromType
 * @param setterParamType   setter 参数类型，用于执行期 converter 查表的 toType
 * @author ZIJIDELU
 */
public record CopyAction(int originGetterIndex, int targetSetterIndex,
                         Class<?> getterReturnType, Class<?> setterParamType) {
}
