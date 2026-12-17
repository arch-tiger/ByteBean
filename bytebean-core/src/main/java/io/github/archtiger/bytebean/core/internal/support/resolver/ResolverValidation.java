package io.github.archtiger.bytebean.core.internal.support.resolver;

import io.github.archtiger.bytebean.core.internal.support.constant.ByteBeanConstant;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.util.Objects;

/**
 * 类级校验层：目标类本身不合格时在入口前置拒绝，直接抛异常，不进入成员遍历。
 *
 * @author ZIJIDELU
 */
final class ResolverValidation {

    private ResolverValidation() {
    }

    /**
     * 公共边界校验：拦截不存在任何实例成员的类型。
     * <p>
     * primitive、void、数组类型没有实例字段、实例方法和构造器，
     * 三个 resolver 入口统一快速失败，避免下游把「类型不支持」误判为「类恰好没有成员」。
     *
     * @param targetClass 目标类
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    static void validateCommon(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");

        if (targetClass.isPrimitive() || targetClass.isArray()) {
            throw new IllegalArgumentException(
                    "ByteBean does not support target class: " + targetClass.getName()
                            + " (primitive, void or array type has no instance members)");
        }
        validateHierarchyDepth(targetClass);
    }

    // 继承链深度先于反射视图收集校验，避免不受信 Class 以极深继承链放大解析开销
    private static void validateHierarchyDepth(Class<?> targetClass) {
        int depth = 0;
        for (Class<?> current = targetClass; current != null; current = current.getSuperclass()) {
            if (++depth > ByteBeanConstant.MAX_HIERARCHY_DEPTH) {
                throw new IllegalArgumentException(MessagePrefixes.RESOLVER_LIMIT_PREFIX
                        + targetClass.getName() + " (hierarchy depth exceeds "
                        + ByteBeanConstant.MAX_HIERARCHY_DEPTH + ")");
            }
        }
    }

    /**
     * 成员数上限校验：在建立元数据之前校验，超限直接拒绝而不是继续放大解析成本。
     *
     * @param targetClass 目标类
     * @param memberCount 对应域反射视图的成员数
     * @throws IllegalArgumentException 成员数超过上限时抛出
     */
    static void checkMemberLimit(Class<?> targetClass, int memberCount) {
        if (memberCount > ByteBeanConstant.MAX_RESOLVED_MEMBERS) {
            throw new IllegalArgumentException(MessagePrefixes.RESOLVER_LIMIT_PREFIX
                    + targetClass.getName() + " (member count " + memberCount + " exceeds "
                    + ByteBeanConstant.MAX_RESOLVED_MEMBERS + ")");
        }
    }
}
