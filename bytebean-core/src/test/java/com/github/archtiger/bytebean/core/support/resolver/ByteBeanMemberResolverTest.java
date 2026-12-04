package com.github.archtiger.bytebean.core.support.resolver;

import com.github.archtiger.bytebean.core.fixtures.resolver.ResolverChildEntity;
import com.github.archtiger.bytebean.core.fixtures.resolver.ResolverPrivateConstructorOnlyEntity;
import com.github.archtiger.bytebean.core.fixtures.resolver.ResolverTargetInterfaceFixture;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ByteBeanMemberResolver} 完整功能测试（FT-001 ~ FT-005）。
 * <p>
 * 依据 `docs/测试用例/ByteBeanMemberResolver测试用例.md` 与 README 操作规则：
 * 字段收录全部实例字段（含父类 private / transient），方法收录全部实例方法（含 private /
 * protected / 包私有），构造器收录当前类全部声明构造器（含 private）。
 * 断言集中在过滤、去重、排序与元数据标记四类结果。
 */
class ByteBeanMemberResolverTest {

    /**
     * FT-001：字段规则解析。
     * <p>
     * 三级排序为类层级 → 类型描述符 → 字段名；static 排除，父类 private / transient 收录，
     * 同名字段保留子类声明，final 只读。
     */
    @Test
    void resolveFieldsAppliesByteBeanRules() {
        List<String> names = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class).stream()
                .map(access -> access.field().getName())
                .toList();

        // 子类字段在前；父类 int 字段按描述符排在 String 字段之前，同类型内按字段名升序。
        assertEquals(List.of(
                "childField",
                "publicField",
                "finalField",
                "protectedField",
                "transientField",
                "defaultField",
                "privateField"
        ), names);

        // static 不属于实例成员；父类 private / transient 按 README 规则进入索引。
        assertFalse(names.contains("staticField"));
        assertTrue(names.contains("privateField"));
        assertTrue(names.contains("transientField"));

        // 同名字段去重后保留子类声明，且子类 public 字段可写。
        ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class).stream()
                .filter(access -> access.field().getName().equals("publicField"))
                .findFirst()
                .ifPresentOrElse(access -> {
                    assertSame(ResolverChildEntity.class, access.field().getDeclaringClass());
                    assertTrue(access.writable());
                }, () -> {
                    throw new AssertionError("publicField should exist");
                });

        // final 字段可读但不可写。
        ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class).stream()
                .filter(access -> access.field().getName().equals("finalField"))
                .findFirst()
                .ifPresentOrElse(access -> assertFalse(access.writable()), () -> {
                    throw new AssertionError("finalField should exist");
                });
    }

    /**
     * FT-002：方法规则解析。
     * <p>
     * README 规定所有实例方法全进索引，不管权限；仅排除 static 与 Object 声明方法。
     * 旧测试误把 private / protected / 包私有方法排除，这里按 README 修正。
     */
    @Test
    void resolveMethodsAppliesByteBeanRules() {
        var accesses = ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class);
        List<String> names = accesses.stream()
                .map(access -> access.method().getName())
                .toList();

        // 按“方法名 + 描述符”排序；全部权限的实例方法均进入索引。
        assertEquals(List.of(
                "childPrivate",
                "childPublic",
                "defaultMethod",
                "getValue",
                "overloaded",
                "overloaded",
                "parentDefault",
                "parentFinal",
                "parentPrivate",
                "parentProtected",
                "parentPublic"
        ), names);
        assertTrue(accesses.stream().allMatch(access -> access.invokable()));

        // 接口默认方法与 private / protected / 包私有实例方法均应进入索引。
        assertTrue(names.contains("defaultMethod"));
        assertTrue(names.contains("childPrivate"));
        assertTrue(names.contains("parentPrivate"));
        assertTrue(names.contains("parentProtected"));
        assertTrue(names.contains("parentDefault"));

        // static 与 Object 声明方法不进入索引。
        assertFalse(names.contains("parentStatic"));
        assertFalse(names.contains("childStatic"));
        assertFalse(names.contains("toString"));

        // 同签名覆写只保留子类声明。
        accesses.stream()
                .filter(access -> access.method().getName().equals("getValue"))
                .findFirst()
                .ifPresentOrElse(access -> assertSame(ResolverChildEntity.class, access.method().getDeclaringClass()), () -> {
                    throw new AssertionError("getValue should exist");
                });
    }

    /**
     * FT-003：接口目标类型的方法解析。
     */
    @Test
    void resolveMethodsKeepsTargetInterfaceMethods() {
        List<String> names = ByteBeanMemberResolver.resolveMethods(ResolverTargetInterfaceFixture.class).stream()
                .map(access -> access.method().getName())
                .toList();

        assertEquals(List.of("abstractMethod", "defaultMethod"), names);
    }

    /**
     * FT-004：构造器规则解析。
     * <p>
     * README 规定当前类所有构造器全进索引；private 构造器也收录并按描述符参与排序。
     */
    @Test
    void resolveConstructorsAppliesByteBeanRules() {
        var accesses = ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class);
        List<Class<?>[]> parameterTypes = accesses.stream()
                .map(access -> access.constructor().getParameterTypes())
                .toList();

        assertEquals(5, parameterTypes.size());
        assertArrayEquals(new Class<?>[0], parameterTypes.get(0));
        assertArrayEquals(new Class<?>[]{double.class}, parameterTypes.get(1));
        assertArrayEquals(new Class<?>[]{int.class}, parameterTypes.get(2));
        assertArrayEquals(new Class<?>[]{long.class}, parameterTypes.get(3));
        assertArrayEquals(new Class<?>[]{String.class}, parameterTypes.get(4));
        assertTrue(accesses.stream().allMatch(access -> access.invokable()));
    }

    /**
     * FT-005：仅 private 构造器类解析。
     * <p>
     * private 构造器不因权限被过滤，仍应返回一个可调用的构造器元数据。
     */
    @Test
    void resolveConstructorsKeepsPrivateOnlyClass() {
        var accesses = ByteBeanMemberResolver.resolveConstructors(ResolverPrivateConstructorOnlyEntity.class);

        assertEquals(1, accesses.size());
        assertArrayEquals(new Class<?>[0], accesses.get(0).constructor().getParameterTypes());
        assertTrue(accesses.get(0).invokable());
    }
}
