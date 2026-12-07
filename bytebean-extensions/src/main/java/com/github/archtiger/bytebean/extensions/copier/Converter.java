package com.github.archtiger.bytebean.extensions.copier;

/**
 * 类型转换器：将来源值转换为目标字段期望的类型，供 {@code BeanCopier} 的 converter 重载入口使用。
 * <p>
 * 单抽象方法，可直接以 lambda 或 method reference 传入（如 {@code Integer::parseInt}、{@code s -> s.trim()}）。
 * 关于 null 语义：{@link ConverterRegistry} 配对阶段 getter 返回 null 时直接跳过 converter，
 * 进入"null 不覆盖"语义（就地写跳过 setter / Record 重建传 null）。converter 内部无需处理 null 输入。
 * <p>
 * 详细设计见 {@code docs/extensions/规范/Converter设计规范.md}。
 *
 * @author ZIJIDELU
 * @param <F> 来源类型（getter 返回类型）
 * @param <T> 目标类型（setter 参数类型 / Record 组件类型）
 */
@FunctionalInterface
public interface Converter<F, T> {

    /**
     * 执行类型转换。
     *
     * @param from 来源值，非 null（getter 返回 null 时 converter 不会被调用）
     * @return 转换后的目标值；返回 null 时就地写路径跳过 setter（与现有"null 不覆盖"语义一致）
     */
    T convert(F from);
}
