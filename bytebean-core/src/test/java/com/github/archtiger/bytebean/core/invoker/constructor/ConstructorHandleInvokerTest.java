package com.github.archtiger.bytebean.core.invoker.constructor;

/**
 * {@link ConstructorHandleInvoker} 完整功能测试（MethodHandle 路径镜像文件）。
 * <p>
 * 依据 {@code docs/测试用例/ConstructorInvoker测试用例.md} 第一部分（用例编号 {@code FT-xxx}），
 * 承载 {@code FT-001 ~ FT-016}、{@code FT-019 ~ FT-024}，用例方法由共用抽象基类
 * {@link AbstractConstructorInvokerTest} 提供，本文件只提供 MethodHandle 路径的 invoker 钩子。
 * <p>
 * <b>已知实现差异（用例文档附录 B 登记）：</b>当前 {@code ConstructorHandleInvoker}
 * 以本类 Lookup 反射目标类构造器，对非 public 构造器（protected / 包私有 / private）
 * 在 {@code of} 构建阶段抛 {@code RuntimeException(IllegalAccessException)}，
 * 与 README「当前类全部权限构造器可创建」契约不符；FT-007 ~ FT-009 按文档契约
 * 断言，实际运行失败以暴露该实现缺陷（依据测试规范「文档与代码冲突时以文档为准」）。
 * 极端边界用例见 {@link ConstructorHandleInvokerBoundaryTest}。
 */
class ConstructorHandleInvokerTest extends AbstractConstructorInvokerTest {

    /**
     * MethodHandle 路径钩子：以 {@code ConstructorHandleInvoker.of} 构建基础 invoker。
     * <p>
     * 目标类存在本类 Lookup 不可访问的构造器（非 public）时，构建阶段抛
     * {@code RuntimeException(IllegalAccessException)}（由 FT-007 ~ FT-009 暴露）。
     *
     * @param targetClass 目标类
     * @return MethodHandle 路径基础 invoker
     */
    @Override
    protected ConstructorInvoker invokerFor(Class<?> targetClass) {
        return ConstructorHandleInvoker.of(targetClass);
    }
}
