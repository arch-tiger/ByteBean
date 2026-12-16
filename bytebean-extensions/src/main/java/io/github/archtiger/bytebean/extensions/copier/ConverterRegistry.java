package io.github.archtiger.bytebean.extensions.copier;

import io.github.archtiger.bytebean.core.support.Internal;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Converter 管理容器：按类型对累积注册 converter，内部就是一张 Map。
 * <p>
 * 核心设计决策：
 * <ul>
 *   <li><b>单 Map 极简存储</b>：key = {@link ConverterKey}(fromType, toType)，
 *       value = Converter。同 key 注册多次，后者覆盖前者（Map 的天然语义，幂等）。</li>
 *   <li><b>Converter 自声明 key</b>：Registry 不做任何类型匹配逻辑——Converter 通过 {@link Converter#getKey()} 自报身份，
 *       Registry 只负责 put/get。</li>
 *   <li><b>Builder 模式累积</b>：{@link #register} 原地 put 返回 {@code this} 支持链式调用，
 *       同一个 Registry 实例可累积多个 converter：{@code registry.register(c1).register(c2)}。</li>
 *   <li><b>与缓存隔离</b>：Registry 不入缓存键——同一类型对在不同业务场景（翻译、Excel 导入、数值截断）
 *       需要不同 converter 配置，缓存后会串场。带 Registry 的调用与无 Registry 共用同一份计划，
 *       转换在执行期按当次配置逐属性查表。</li>
 *   <li><b>多场景隔离靠实例</b>：不同场景维护不同的 Registry 实例，
 *       不在一个 Registry 里塞多个同 key converter 用 fieldName 分流。</li>
 * </ul>
 * <p>
 * 详细设计见 {@code docs/extensions/规范/ai-Converter设计规范.md}。
 *
 * @author ZIJIDELU
 */
public final class ConverterRegistry {

    private static final ConverterRegistry EMPTY = new ConverterRegistry(Collections.emptyMap());

    /**
     * 内置转换器集合：字符串解析、数值转字符串、数值无损拓宽。
     * <p>
     * 类初始化时构建一次；{@link #defaults()} 每次向新注册表逐个注册，实例之间互不影响。
     * 枚举不纳入：{@link ConverterKey} 是精确类型对，启动期无法预知调用方的枚举类。
     */
    private static final List<Converter<?, ?>> DEFAULT_CONVERTERS = List.of(
            Converter.of(String.class, Integer.class, from -> parse(from, "Integer", Integer::parseInt)),
            Converter.of(String.class, Long.class, from -> parse(from, "Long", Long::parseLong)),
            Converter.of(String.class, Short.class, from -> parse(from, "Short", Short::parseShort)),
            Converter.of(String.class, Byte.class, from -> parse(from, "Byte", Byte::parseByte)),
            Converter.of(String.class, Double.class, from -> parse(from, "Double", Double::parseDouble)),
            Converter.of(String.class, Float.class, from -> parse(from, "Float", Float::parseFloat)),
            Converter.of(String.class, BigDecimal.class, from -> parse(from, "BigDecimal", BigDecimal::new)),
            Converter.of(String.class, BigInteger.class, from -> parse(from, "BigInteger", BigInteger::new)),
            Converter.of(String.class, Boolean.class, ConverterRegistry::toBoolean),
            Converter.of(String.class, Character.class, ConverterRegistry::toCharacter),
            Converter.of(String.class, LocalDate.class, from -> parse(from, "LocalDate", LocalDate::parse)),
            Converter.of(String.class, LocalDateTime.class, from -> parse(from, "LocalDateTime", LocalDateTime::parse)),
            Converter.of(String.class, LocalTime.class, from -> parse(from, "LocalTime", LocalTime::parse)),
            Converter.of(String.class, Instant.class, from -> parse(from, "Instant", Instant::parse)),
            Converter.of(String.class, Duration.class, from -> parse(from, "Duration", Duration::parse)),
            Converter.of(String.class, UUID.class, from -> parse(from, "UUID", UUID::fromString)),
            Converter.of(Integer.class, String.class, from -> from == null ? null : from.toString()),
            Converter.of(Long.class, String.class, from -> from == null ? null : from.toString()),
            Converter.of(Short.class, String.class, from -> from == null ? null : from.toString()),
            Converter.of(Byte.class, String.class, from -> from == null ? null : from.toString()),
            Converter.of(BigDecimal.class, String.class, from -> from == null ? null : from.toString()),
            Converter.of(Integer.class, Long.class, from -> from == null ? null : Long.valueOf(from.longValue())),
            Converter.of(Integer.class, Double.class, from -> from == null ? null : Double.valueOf(from.doubleValue())),
            Converter.of(Integer.class, BigDecimal.class, from -> from == null ? null : BigDecimal.valueOf(from.longValue())),
            Converter.of(Short.class, Long.class, from -> from == null ? null : Long.valueOf(from.longValue())),
            Converter.of(Short.class, Double.class, from -> from == null ? null : Double.valueOf(from.doubleValue())),
            Converter.of(Short.class, BigDecimal.class, from -> from == null ? null : BigDecimal.valueOf(from.longValue())),
            Converter.of(Byte.class, Long.class, from -> from == null ? null : Long.valueOf(from.longValue())),
            Converter.of(Byte.class, Double.class, from -> from == null ? null : Double.valueOf(from.doubleValue())),
            Converter.of(Byte.class, BigDecimal.class, from -> from == null ? null : BigDecimal.valueOf(from.longValue())),
            Converter.of(Long.class, BigDecimal.class, from -> from == null ? null : BigDecimal.valueOf(from))
    );

    /**
     * 单 Map：key = fromType + toType 类型对，value = Converter。同 key 后者覆盖前者；支持并发注册与查找。
     */
    private final Map<ConverterKey, Converter<?, ?>> registry;

    /**
     * 创建空 Registry。
     */
    public ConverterRegistry() {
        this.registry = new ConcurrentHashMap<>();
    }

    /**
     * 私有构造器：用于 {@link #empty()} 单例。
     *
     * @param registry Map 存储（不可变）
     */
    private ConverterRegistry(Map<ConverterKey, Converter<?, ?>> registry) {
        this.registry = registry;
    }

    /**
     * 获取不可变空 Registry 单例；在其上调用 {@link #register} 抛 {@link UnsupportedOperationException}。
     *
     * @return 空 Registry 单例
     */
    public static ConverterRegistry empty() {
        return EMPTY;
    }

    /**
     * 创建已注册全部内置转换器的注册表，可继续链式注册覆盖。
     * <p>
     * 覆盖范围见 {@code docs/extensions/规范/ai-Converter设计规范.md} §10.2。
     * 每次调用返回新实例，不与其它注册表共享；内置转换器对 {@code null} 输入返回 {@code null}。
     *
     * @return 新的注册表实例
     */
    public static ConverterRegistry defaults() {
        return new ConverterRegistry().registerAll(DEFAULT_CONVERTERS);
    }

    /**
     * 注册一个 converter，原地 put 返回 this 支持链式调用。
     * <p>
     * 从 converter 自声明的 {@link Converter#getKey()} 取 key，put 进 Map。
     * 同 key 已有 converter 会被覆盖（后者覆盖前者，保持幂等）。
     *
     * @param converter 要注册的 converter，非 null
     * @return this，支持链式调用
     * @throws UnsupportedOperationException 在 {@link #empty()} 返回的不可变单例上注册时抛出
     */
    public ConverterRegistry register(Converter<?, ?> converter) {
        Objects.requireNonNull(converter, "converter must not be null");
        final ConverterKey key = converter.getKey();
        if (key == null || key.fromType() == null || key.toType() == null) {
            throw new IllegalArgumentException("converter.getKey() must return a non-null ConverterKey with non-null fromType/toType");
        }
        registry.put(key, converter);
        return this;
    }

    /**
     * 批量注册 converter，原地 put 返回 this 支持链式调用。
     *
     * @param converters 要注册的 converter 列表，非 null；元素非 null
     * @return this，支持链式调用
     */
    public ConverterRegistry registerAll(List<Converter<?, ?>> converters) {
        Objects.requireNonNull(converters, "converters must not be null");
        for (Converter<?, ?> converter : converters) {
            register(converter);
        }
        return this;
    }

    // ------------------------------------------------------------------------
    // 暴露给 CopyPlanBuilder 的内部 API
    // ------------------------------------------------------------------------

    /**
     * 查表：按 ConverterKey 返回匹配的 converter，O(1)。找不到返回 null。
     * <p>
     * ConverterKey 由调用方构造（一般是 new ConverterKey(getterReturnType, setterParamType)），
     * Registry 只负责从内部 Map 取值，不做额外包装。
     * <p>
     * 仅供复制计划构建期使用，属于内部 API：签名与行为可随版本演进，不承诺外部兼容。
     *
     * @param key 转换键，非 null
     * @return 匹配的 converter，找不到返回 null
     */
    @Internal
    public Converter<?, ?> lookup(ConverterKey key) {
        return registry.get(key);
    }

    /**
     * Registry 是否为空（Map 无任何 converter）。
     * BeanCopier 入口层用 {@code registry == null || registry.isEmpty()} 判断是否退化为无 Registry 的缓存快路径。
     *
     * @return true 表示无任何 converter
     */
    public boolean isEmpty() {
        return registry.isEmpty();
    }

    // 字符串按目标类型解析：失败统一包装为 IllegalArgumentException 并保留 cause
    private static <T> T parse(String from, String targetType, Function<String, T> parser) {
        if (from == null) {
            return null;
        }
        try {
            return parser.apply(from.trim());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Cannot convert '" + from + "' to " + targetType, e);
        }
    }

    // 只接受 true / false，忽略大小写与首尾空白；其他值按解析失败处理
    private static Boolean toBoolean(String from) {
        if (from == null) {
            return null;
        }
        final String value = from.trim();
        if ("true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        throw new IllegalArgumentException("Cannot convert '" + from + "' to Boolean");
    }

    // 字符转换要求去空白后长度为 1
    private static Character toCharacter(String from) {
        if (from == null) {
            return null;
        }
        final String value = from.trim();
        if (value.length() != 1) {
            throw new IllegalArgumentException("Cannot convert '" + from + "' to Character");
        }
        return value.charAt(0);
    }
}
