package com.github.archtiger.bytebean.extensions.copier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Converter 不可变容器：按类型对和可选字段名注册 converter，供 {@code BeanCopier} converter 重载入口使用。
 * <p>
 * 核心设计决策：
 * <ul>
 *   <li><b>不可变语义</b>：{@link #register} 返回新实例，不修改原实例。调用方可安全地持有一个 Registry 多次使用。</li>
 *   <li><b>内部就是 List</b>：Registry 不做类型匹配逻辑（匹配由 {@code CopyPlanBuilder} 负责），只负责存储 Entry。</li>
 *   <li><b>与缓存隔离</b>：Registry 不入缓存键——同一类型对在不同业务场景（翻译、Excel 导入、数值截断）
 *       需要不同 converter 配置，缓存后会串场。带 Registry 的调用每次现解析配对计划。</li>
 * </ul>
 * <p>
 * 详细设计见 {@code docs/extensions/规范/Converter设计规范.md}。
 *
 * @author ZIJIDELU
 */
public final class ConverterRegistry {

    /**
     * Registry 内部存储条目，公开给 {@code CopyPlanBuilder}（copier/internal 包）使用，不对外承诺稳定 API。
     *
     * @param fieldName 字段名；{@code null} 表示通用（不限字段），非 null 表示字段级精确匹配
     * @param fromType  来源类型（getter 返回类型），{@code Class.equals} 精确匹配
     * @param toType    目标类型（setter 参数类型 / Record 组件类型），{@code Class.equals} 精确匹配
     * @param converter 转换函数
     */
    public record Entry(
            String fieldName,
            Class<?> fromType,
            Class<?> toType,
            Converter<?, ?> converter
    ) {}

    /**
     * 单例空 Registry：entries 为空列表。
     * BeanCopier 入口层用 {@code registry == null || registry.entries().isEmpty()} 判断是否转发到缓存路径。
     */
    private static final ConverterRegistry EMPTY = new ConverterRegistry(Collections.emptyList());

    /** 有序条目列表，不可变（构造时用 Collections.unmodifiableList 包装）。 */
    private final List<Entry> entries;

    /**
     * 私有构造器：强制通过 {@link #empty()}、{@link #register(Class, Class, Converter)}
     * 或 {@link #register(String, Class, Class, Converter)} 创建实例。
     *
     * @param entries 条目列表
     */
    private ConverterRegistry(List<Entry> entries) {
        this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
    }

    /**
     * 获取空 Registry 单例。
     *
     * @return 空 Registry（entries 为空列表）
     */
    public static ConverterRegistry empty() {
        return EMPTY;
    }

    /**
     * 注册通用 converter（不限字段名）。
     * <p>
     * 该类型对的所有字段都尝试匹配，字段级显式注册优先于通用注册。
     *
     * @param fromType  来源类型（getter 返回类型），须为具体 Class
     * @param toType    目标类型（setter 参数类型 / Record 组件类型），须为具体 Class
     * @param converter 转换函数，非 null
     * @return 新 Registry 实例（原实例不变）
     */
    public ConverterRegistry register(Class<?> fromType, Class<?> toType, Converter<?, ?> converter) {
        return registerInternal(null, fromType, toType, converter);
    }

    /**
     * 注册字段级 converter。
     * <p>
     * 仅字段名精确匹配时生效，字段级注册优先于同类型对的通用注册。
     *
     * @param fieldName 字段名（来自目标 setter 或 Record 组件名），非 null
     * @param fromType  来源类型（getter 返回类型），须为具体 Class
     * @param toType    目标类型（setter 参数类型 / Record 组件类型），须为具体 Class
     * @param converter 转换函数，非 null
     * @return 新 Registry 实例（原实例不变）
     */
    public ConverterRegistry register(String fieldName, Class<?> fromType, Class<?> toType, Converter<?, ?> converter) {
        if (fieldName == null) {
            throw new IllegalArgumentException("fieldName must not be null; use the 3-arg register for generic converters");
        }
        return registerInternal(fieldName, fromType, toType, converter);
    }

    /**
     * 内部注册实现：参数校验 + 构造新 List + 构造新 Registry。
     *
     * @param fieldName 字段名（null = 通用）
     * @param fromType  来源类型
     * @param toType    目标类型
     * @param converter 转换函数
     * @return 新 Registry 实例
     */
    private ConverterRegistry registerInternal(String fieldName, Class<?> fromType, Class<?> toType, Converter<?, ?> converter) {
        if (fromType == null) {
            throw new NullPointerException("fromType must not be null");
        }
        if (toType == null) {
            throw new NullPointerException("toType must not be null");
        }
        if (converter == null) {
            throw new NullPointerException("converter must not be null");
        }
        final List<Entry> newEntries = new ArrayList<>(this.entries);
        newEntries.add(new Entry(fieldName, fromType, toType, converter));
        return new ConverterRegistry(newEntries);
    }

    /**
     * 获取有序条目列表，公开给 {@code CopyPlanBuilder}（copier/internal 包）使用，不对外承诺稳定 API。
     * <p>
     * 返回的列表是不可变的（Collections.unmodifiableList），但 Entry 本身的 converter 引用是 final 的。
     *
     * @return 条目列表
     */
    public List<Entry> entries() {
        return entries;
    }
}
