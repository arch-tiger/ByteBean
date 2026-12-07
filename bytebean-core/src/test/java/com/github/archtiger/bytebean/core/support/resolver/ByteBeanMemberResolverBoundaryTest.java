package com.github.archtiger.bytebean.core.support.resolver;

import com.github.archtiger.bytebean.core.fixtures.resolver.ResolverAbstractEntity;
import com.github.archtiger.bytebean.core.fixtures.resolver.ResolverEnumFixture;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ByteBeanMemberResolver} 极端边界测试（EB-001 ~ EB-005）。
 * <p>
 * 依据 docs/core/测试用例/ByteBeanMemberResolver测试用例.md，验证 null、非法类型、
 * abstract/enum 硬约束与无实例成员类型的拦截行为。
 */
class ByteBeanMemberResolverBoundaryTest {

    /**
     * EB-001：null 目标类在三个入口均快速失败。
     */
    @Test
    void eb001NullTargetClassThrowsNullPointerException() {
        assertThrows(NullPointerException.class, () -> ByteBeanMemberResolver.resolveFields(null));
        assertThrows(NullPointerException.class, () -> ByteBeanMemberResolver.resolveMethods(null));
        assertThrows(NullPointerException.class, () -> ByteBeanMemberResolver.resolveConstructors(null));
    }

    /**
     * EB-002：primitive / void / 数组类型没有实例成员，三个入口统一拒绝。
     */
    @Test
    void eb002UnsupportedTypesThrowIllegalArgumentException() {
        for (Class<?> type : new Class<?>[]{int.class, void.class, String[].class}) {
            assertThrows(IllegalArgumentException.class, () -> ByteBeanMemberResolver.resolveFields(type));
            assertThrows(IllegalArgumentException.class, () -> ByteBeanMemberResolver.resolveMethods(type));
            assertThrows(IllegalArgumentException.class, () -> ByteBeanMemberResolver.resolveConstructors(type));
        }
    }

    /**
     * EB-003：abstract 类的构造器解析被类级别硬约束拒绝。
     */
    @Test
    void eb003AbstractClassConstructorIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverAbstractEntity.class));
    }

    /**
     * EB-004：enum 类型的构造器解析被类级别硬约束拒绝。
     */
    @Test
    void eb004EnumClassConstructorIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverEnumFixture.class));
    }

    /**
     * EB-005：Object 无实例字段，且其声明方法被硬约束排除，两个入口返回空列表。
     */
    @Test
    void eb005NoInstanceMembersReturnsEmptyList() {
        assertTrue(ByteBeanMemberResolver.resolveFields(Object.class).isEmpty());
        assertTrue(ByteBeanMemberResolver.resolveMethods(Object.class).isEmpty());
    }
}
