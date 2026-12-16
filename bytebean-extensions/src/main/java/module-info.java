/**
 * ByteBean 扩展模块：Bean / Record 复制与类型转换。
 * <p>
 * 只导出 {@code extensions.copier}；复制计划解析与内部工具位于未导出的
 * {@code extensions.copier.internal}，边界依据见 {@code docs/工程规范.md} §4.3。
 */
module io.github.archtiger.bytebean.extensions {

    requires transitive io.github.archtiger.bytebean.core;
    // 计划缓存直接用 shaded Caffeine，与 core 共用同一份重定位类
    requires io.github.archtiger.bytebean.shaded;

    exports io.github.archtiger.bytebean.extensions.copier;
}
