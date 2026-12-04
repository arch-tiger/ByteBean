package com.github.archtiger.bytebean.core.invoker.constructor;

/**
 * {@link ConstructorByteCodeInvoker} 完整功能测试（字节码路径镜像文件）。
 * <p>
 * 依据 {@code docs/测试用例/ConstructorInvoker测试用例.md} 第一部分（用例编号 {@code FT-xxx}），
 * 承载 {@code FT-001 ~ FT-016}、{@code FT-019 ~ FT-024}，用例方法由共用抽象基类
 * {@link AbstractConstructorInvokerTest} 提供，本文件只提供字节码路径的 invoker 钩子。
 * <p>
 * 公共约定 6：镜像测试直接调用基础实现类（{@code ConstructorByteCodeInvoker.of}），
 * 不经工厂阈值限制；字节码路径以目标类 nestmate 隐藏类承载调用
 * （可访问 private / protected / 包私有构造器，见 FT-006 ~ FT-009）。
 * 极端边界用例见 {@link ConstructorByteCodeInvokerBoundaryTest}。
 */
class ConstructorByteCodeInvokerTest extends AbstractConstructorInvokerTest {

    /**
     * 字节码路径钩子：以 {@code ConstructorByteCodeInvoker.of} 构建基础 invoker。
     * <p>
     * 超阈值目标类（构造器数 > 20）生成失败时按设计返回 null（由 FT-024 显式处理）；
     * 其余场景生成失败亦返回 null，由具体用例的 assertNotNull 兜底暴露。
     *
     * @param targetClass 目标类
     * @return 字节码路径基础 invoker；生成失败时为 null
     */
    @Override
    protected ConstructorInvoker invokerFor(Class<?> targetClass) {
        return ConstructorByteCodeInvoker.of(targetClass);
    }
}
