package com.github.archtiger.bytebean.extensions.copier;

import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * 类型转换器：自描述单元，负责类型转换的全部逻辑（类型对匹配 + 转换逻辑）。
 * <p>
 * 三种使用方式：
 * <ul>
 *   <li><b>通用 converter</b>：{@link #generic(Class, Class, Function)}，覆盖该类型对的所有字段</li>
 *   <li><b>字段级 converter</b>：{@link #field(Class, Class, BiFunction)}，内部按 fieldName 分流处理</li>
 *   <li><b>自定义实现</b>：实现完整接口（getType + getKey + convert），灵活度最高</li>
 * </ul>
 * Converter 内部通过 {@link ConverterRegistry} 注册，Registry 只负责存储与查表，
 * 不做任何类型匹配逻辑（匹配由 Converter.getKey() + getType() 自声明）。
 * <p>
 * Converter 自描述的好处：
 * <ul>
 *   <li>Registry 内部就是 {@code Map<ConverterKey, Converter>}，O(1) 查表，不用遍历 List</li>
 *   <li>通用与字段级物理隔离——Registry 内部用两张独立 Map（generic + field），天然不冲突</li>
 *   <li>Converter 可以内部实现字段名分流（同一个 from→to 类型对下，不同字段用不同转换逻辑）</li>
 * </ul>
 * <p>
 * 关于 null 语义：就地写路径 getter 返回 null 时直接跳过 converter；
 * Record 重建路径 getter 返回 null 时 converter 仍会被调用（支持 null → 默认值填充）。
 * <p>
 * 详细设计见 {@code docs/extensions/规范/Converter设计规范.md}。
 *
 * @author ZIJIDELU
 * @param <F> 来源类型（getter 返回类型）
 * @param <T> 目标类型（setter 参数类型 / Record 组件类型）
 */
public interface Converter<F, T> {

    /**
     * Converter 类型枚举：区分通用（不限字段）与字段级（按 fieldName 分流）。
     */
    enum Type {
        /** 通用：该类型对的所有字段都尝试匹配，优先级低于同类型对的 FIELD_SPECIFIC converter */
        GENERIC,
        /** 字段级：converter 内部通过 fieldName 参数区分不同字段的转换逻辑 */
        FIELD_SPECIFIC
    }

    /**
     * 自声明 converter 类型（GENERIC / FIELD_SPECIFIC）。
     *
     * @return converter 类型
     */
    Type getType();

    /**
     * 自声明匹配键（fromType + toType 类型对）。
     * Registry 以此作为 Map key，查找时直接 get，O(1)。
     *
     * @return 转换类型对匹配键
     */
    ConverterKey getKey();

    /**
     * 执行类型转换。
     *
     * @param fieldName 目标字段名（来自 setter 或 Record 组件名）；
     *                  GENERIC converter 可忽略此参数，FIELD_SPECIFIC converter 用它分流
     * @param from      来源值；就地写路径保证非 null，重建路径可能为 null（支持 null → 默认值填充）
     * @return 转换后的目标值；返回 null 时就地写路径跳过 setter（与"null 不覆盖"语义一致）
     */
    T convert(String fieldName, F from);

    // ------------------------------------------------------------------------
    // 静态工厂方法
    // ------------------------------------------------------------------------

    /**
     * 创建通用 converter（GENERIC）：覆盖该类型对的所有字段，忽略 fieldName 参数。
     * <p>
     * 最简用法：{@code Converter.generic(String.class, Integer.class, Integer::parseInt)}
     *
     * @param fromType 来源类型，非 null
     * @param toType   目标类型，非 null
     * @param fn       转换函数，非 null
     * @param <F>      来源类型
     * @param <T>      目标类型
     * @return 通用 converter（GENERIC）
     */
    static <F, T> Converter<F, T> generic(Class<F> fromType, Class<T> toType, Function<F, T> fn) {
        Objects.requireNonNull(fromType, "fromType must not be null");
        Objects.requireNonNull(toType, "toType must not be null");
        Objects.requireNonNull(fn, "fn must not be null");
        final ConverterKey key = new ConverterKey(fromType, toType);
        return new Converter<>() {
            @Override public Type getType() { return Type.GENERIC; }
            @Override public ConverterKey getKey() { return key; }
            @Override public T convert(String fieldName, F from) { return fn.apply(from); }
        };
    }

    /**
     * 创建字段级 converter（FIELD_SPECIFIC）：接收 fieldName，内部自行按字段分流。
     * <p>
     * 用法：{@code Converter.field(String.class, Integer.class, (fieldName, from) -> switch(fieldName) { ... })}
     * 同一个 from→to 类型对的多字段转换逻辑，全部在 converter 内部通过 fieldName 分流处理。
     *
     * @param fromType 来源类型，非 null
     * @param toType   目标类型，非 null
     * @param fn       转换函数（fieldName + from → to），非 null
     * @param <F>      来源类型
     * @param <T>      目标类型
     * @return 字段级 converter（FIELD_SPECIFIC）
     */
    static <F, T> Converter<F, T> field(Class<F> fromType, Class<T> toType, BiFunction<String, F, T> fn) {
        Objects.requireNonNull(fromType, "fromType must not be null");
        Objects.requireNonNull(toType, "toType must not be null");
        Objects.requireNonNull(fn, "fn must not be null");
        final ConverterKey key = new ConverterKey(fromType, toType);
        return new Converter<>() {
            @Override public Type getType() { return Type.FIELD_SPECIFIC; }
            @Override public ConverterKey getKey() { return key; }
            @Override public T convert(String fieldName, F from) { return fn.apply(fieldName, from); }
        };
    }
}
