package io.github.archtiger.bytebean.core.invoker.method;

/**
 * 方法调用入口共享的零长参数数组。
 * <p>
 * 零长数组不可写入元素，可安全共享给任意调用方，避免每个零参调用点分配一次。
 * 仅供 {@link AbstractRawMethodInvoker} 的零参定长实现使用，属包内实现细节。
 */
final class MethodInvokerArgs {

    /** 共享零长参数数组，禁止替换为可变数组。 */
    static final Object[] EMPTY = new Object[0];

    private MethodInvokerArgs() {
    }
}
