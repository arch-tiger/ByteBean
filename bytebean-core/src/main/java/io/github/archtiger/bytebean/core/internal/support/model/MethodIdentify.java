package io.github.archtiger.bytebean.core.internal.support.model;

/**
 * 方法唯一标识，把 {@link MethodAccessMeta} 与全局索引绑定。
 *
 * @param access 方法访问元数据
 * @param index  方法索引
 * @author ZIJIDELU
 */
public record MethodIdentify(
        MethodAccessMeta access,
        int index
) {
}
