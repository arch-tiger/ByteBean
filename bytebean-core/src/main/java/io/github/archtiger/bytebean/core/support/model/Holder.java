package io.github.archtiger.bytebean.core.support.model;

import org.jspecify.annotations.Nullable;

/**
 * 泛型持有者，用于缓存「可能不存在」的值。
 * <p>
 * 相比 null 返回，显式区分「有值」（{@link #nonEmpty()} 为 true）与「空」
 * （{@link #empty()}），避免调用方遗漏判空；{@link #EMPTY} 为共享空实例。
 * <p>
 * {@link #value()} 在空 Holder 上返回 null；需要直接取非空值时使用 {@link #valueOrThrow()}。
 *
 * @param <T> 持有值的类型
 * @author ZIJIDELU
 */
public record Holder<T>(@Nullable T value) {

    /**
     * 共享的空实例。
     */
    public static final Holder<?> EMPTY = new Holder<>(null);

    /**
     * 创建持有值的 Holder。
     *
     * @param value 持有值
     * @param <T>   持有值的类型
     * @return 非空的 Holder
     */
    public static <T> Holder<T> of(T value) {
        if (value == null) {
            return empty();
        }

        return new Holder<>(value);
    }

    /**
     * 获取空 Holder。
     *
     * @param <T> 持有值的类型
     * @return 空 Holder
     */
    @SuppressWarnings("unchecked")
    public static <T> Holder<T> empty() {
        return (Holder<T>) EMPTY;
    }

    /**
     * 获取非空值。
     *
     * @return 持有的值
     * @throws IllegalStateException Holder 为空时抛出
     */
    public T valueOrThrow() {
        if (value == null) {
            throw new IllegalStateException("Holder is empty");
        }
        return value;
    }

    /**
     * 是否持有非空值。
     *
     * @return 值非空时返回 true
     */
    public boolean nonEmpty() {
        return value != null;
    }

    /**
     * 是否为空值。
     *
     * @return 值为空时返回 true
     */
    public boolean isEmpty() {
        return value == null;
    }
}