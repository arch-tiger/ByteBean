package com.github.archtiger.bytebean.core.invoker.constructor;

/**
 * {@link ConstructorHandleInvoker} 完整功能测试（MethodHandle 路径镜像文件）。
 * <p>
 * 依据 {@code docs/测试用例/ConstructorInvoker测试用例.md} 第一部分（用例编号 {@code FT-xxx}），
 * 承载 {@code FT-001 ~ FT-016}、{@code FT-019 ~ FT-024}，用例方法由共用抽象基类
 * {@link AbstractConstructorInvokerTest} 提供，本文件只提供 MethodHandle 路径的 invoker 钩子。
 * <p>
 * 历史差异已修复：{@code ConstructorHandleInvoker.of} 原以本类 Lookup 反射目标类构造器，
 * 对非 public 构造器（protected / 包私有 / private）在构建阶段抛
 * {@code RuntimeException(IllegalAccessException)}；现改用
 * {@code MethodHandles.privateLookupIn(targetClass, LOOKUP)} 取得私有访问权限，
 * FT-006 ~ FT-009 四条权限用例均已转绿（约束：目标类所在包需对调用方模块开放）。
 * 极端边界用例见 {@link ConstructorHandleInvokerBoundaryTest}。
 */
class ConstructorHandleInvokerTest extends AbstractConstructorInvokerTest {

    /**
     * MethodHandle 路径钩子：以 {@code ConstructorHandleInvoker.of} 构建基础 invoker。
     * <p>
     * 目标类构造器含非 public 权限时，由 {@code privateLookupIn} 赋予的私有访问权限正常反射。
     *
     * @param targetClass 目标类
     * @return MethodHandle 路径基础 invoker
     */
    @Override
    protected ConstructorInvoker invokerFor(Class<?> targetClass) {
        return ConstructorHandleInvoker.of(targetClass);
    }
}
