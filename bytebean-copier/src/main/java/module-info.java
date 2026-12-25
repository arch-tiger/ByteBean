/**
 * ByteBean Copier 模块：Bean / Record 复制与类型转换。
 * <p>
 * 只导出 {@code copier}；复制计划解析与内部工具位于未导出的
 * {@code copier.internal}。
 */
module io.github.archtiger.bytebean.copier {

    requires transitive io.github.archtiger.bytebean.core;
    // 计划缓存直接用 shaded Caffeine，与 core 共用同一份重定位类
    requires io.github.archtiger.bytebean.shaded.caffeine;
    // 仅编译期使用：纯注解库，运行期不读取；注解为 RUNTIME retention，缺失时反射自动忽略
    requires static org.jspecify;

    exports io.github.archtiger.bytebean.copier;
}
