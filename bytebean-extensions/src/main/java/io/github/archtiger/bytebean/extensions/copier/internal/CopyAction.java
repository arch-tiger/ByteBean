package io.github.archtiger.bytebean.extensions.copier.internal;

import io.github.archtiger.bytebean.extensions.copier.ConverterKey;

/**
 * 复制动作：描述「就地写」执行计划中的单个属性复制对。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 * record 字段天然 final，保证执行计划整体不可变、多线程共享安全。
 * <p>
 * 执行方式在构建期固化，执行期不再比较类型、不再构造转换键：
 * <ul>
 *   <li>{@code typedCode} 是入口形态：两侧类型相同且为基本类型时取对应类型码，执行期直接调用类型化定长入口；
 *       引用类型与类型不匹配取 {@link #TYPE_OBJECT}；</li>
 *   <li>{@code strictMatch} 是两侧类型是否相同，执行期据此判断能否直接写入；</li>
 *   <li>{@code converterKey} 是构建期生成的转换键，执行期只用于查表，避免每次复制为每个属性新建键对象。</li>
 * </ul>
 *
 * @param originGetterIndex 来源对象 getter 的索引化 API 下标
 * @param targetSetterIndex 目标对象 setter 的索引化 API 下标
 * @param typedCode         入口形态：{@link #TYPE_OBJECT} 或对应基本类型码
 * @param strictMatch       来源类型与目标类型是否相同
 * @param converterKey      该属性类型对的转换键，构建期生成
 * @author ZIJIDELU
 */
record CopyAction(int originGetterIndex, int targetSetterIndex, int typedCode,
                  boolean strictMatch, ConverterKey converterKey) {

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
