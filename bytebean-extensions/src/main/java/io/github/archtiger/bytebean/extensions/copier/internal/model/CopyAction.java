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
 * <p>
 * {@code typedCode} 是构建期固化的入口形态：两侧类型完全相同且为基本类型时取对应类型码，
 * 快路径据此直接调用类型化定长入口；其余情况取 {@link #TYPE_OBJECT} 走 Object 路径。
 *
 * @param originGetterIndex 来源对象 getter 的索引化 API 下标
 * @param targetSetterIndex 目标对象 setter 的索引化 API 下标
 * @param getterReturnType  getter 返回类型，用于执行期 converter 查表的 fromType
 * @param setterParamType   setter 参数类型，用于执行期 converter 查表的 toType
 * @param typedCode         入口形态：{@link #TYPE_OBJECT} 或对应基本类型码
 * @author ZIJIDELU
 */
public record CopyAction(int originGetterIndex, int targetSetterIndex,
                         Class<?> getterReturnType, Class<?> setterParamType, int typedCode) {

    /** Object 路径：引用类型、类型不匹配或需要 converter 时使用。 */
    public static final int TYPE_OBJECT = 0;

    /** int 属性的类型化入口。 */
    public static final int TYPE_INT = 1;

    /** long 属性的类型化入口。 */
    public static final int TYPE_LONG = 2;

    /** float 属性的类型化入口。 */
    public static final int TYPE_FLOAT = 3;

    /** double 属性的类型化入口。 */
    public static final int TYPE_DOUBLE = 4;

    /** boolean 属性的类型化入口。 */
    public static final int TYPE_BOOLEAN = 5;

    /** byte 属性的类型化入口。 */
    public static final int TYPE_BYTE = 6;

    /** short 属性的类型化入口。 */
    public static final int TYPE_SHORT = 7;

    /** char 属性的类型化入口。 */
    public static final int TYPE_CHAR = 8;
}
