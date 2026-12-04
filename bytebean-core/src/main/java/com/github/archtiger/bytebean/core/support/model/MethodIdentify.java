package com.github.archtiger.bytebean.core.support.model;

/**
 * 方法唯一标识。
 * <p>
 * 底层反射方法统一通过 {@link #access()} 取得 {@link MethodAccessMeta} 后再调用
 * {@link MethodAccessMeta#method()} 获取，本 record 不再提供 {@code method()} 转发方法，
 * 避免同一份元数据出现两个访问入口。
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
