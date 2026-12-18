/**
 * ByteBean 核心模块：聚合访问器、调用接口与两套基础 invoker 均位于导出包。
 * <p>
 * 未导出包（{@code core.internal.support}、{@code core.internal.bytecode}）属于实现细节，
 * 模块路径上编译期不可访问；导出包 {@code core.invoker.*} 中的基础实现标 {@code @Internal}，可访问但不承诺兼容。
 */
module io.github.archtiger.bytebean.core {

    requires io.github.archtiger.bytebean.shaded.caffeine;

    // 仅编译期使用：ASM 在打包阶段被 relocate 进本模块，运行期不需要对应模块
    requires static org.objectweb.asm;
    // 仅编译期使用：纯注解库，core 运行期不读取；注解为 RUNTIME retention，缺失时反射自动忽略
    requires static org.jspecify;

    exports io.github.archtiger.bytebean.core;
    exports io.github.archtiger.bytebean.core.invoker.field;
    exports io.github.archtiger.bytebean.core.invoker.method;
    exports io.github.archtiger.bytebean.core.invoker.constructor;
}
