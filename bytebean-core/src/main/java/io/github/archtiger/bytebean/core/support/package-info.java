/**
 * core 的内部支撑包：解析、分组、元数据、常量、工具与降级评分。
 * <p>
 * 本包及子包（{@code algo} / {@code constant} / {@code model} / {@code resolver} / {@code utils}）都不属于
 * README 的对外契约，只有 {@link io.github.archtiger.bytebean.core.support.model.Holder} 经
 * {@code *Accessors.of} 的返回类型进入契约。其余类型可新增、改签名或下沉为包私有；需跨模块可见的
 * 非契约类型另标 {@link io.github.archtiger.bytebean.core.support.Internal}。
 */
package io.github.archtiger.bytebean.core.support;
