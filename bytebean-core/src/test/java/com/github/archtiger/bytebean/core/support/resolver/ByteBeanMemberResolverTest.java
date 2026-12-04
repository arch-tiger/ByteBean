package com.github.archtiger.bytebean.core.support.resolver;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ByteBeanMemberResolver} 规则测试。
 * <p>
 * ReflectUtil 只负责提供 Hutool 语义的原始反射视图；ByteBean 自己的成员准入规则全部由
 * resolver 完成。本类分别验证字段、方法、构造器三类成员的过滤、去重与排序结果：
 * <ul>
 *   <li>字段：排除 static/transient/父类 private，同名字段保留子类声明，final 不可写；</li>
 *   <li>方法：只保留 public 实例方法，排除 Object/static/private 方法，接口默认方法按普通方法处理，覆写保留子类声明；</li>
 *   <li>构造器：排除 private，按参数数量与描述符排序。</li>
 * </ul>
 * 测试夹具刻意把不同可见性、继承、覆写和重载场景集中到少量类中，便于集中断言规则边界。
 */
class ByteBeanMemberResolverTest {

    /**
     * 提供接口默认方法，用于验证 resolver 会将 public 实例默认方法纳入索引。
     */
    interface DefaultMethodHolder {
        default void defaultMethod() {
        }
    }

    /**
     * 目标类型为接口时的夹具：
     * 接口自身声明的抽象方法和默认方法都应该被 resolver 保留。
     */
    interface TargetInterface {
        void abstractMethod();

        default void defaultMethod() {
        }
    }

    /**
     * 父类夹具：覆盖字段、方法、构造器的父类侧规则。
     */
    static class Parent implements DefaultMethodHolder {
        // 父类 public/protected/default 字段应进入索引
        public String publicField = "parent-public";
        protected int protectedField = 1;
        String defaultField = "parent-default";

        // 父类 private 字段不应进入索引
        private String privateField = "parent-private";

        // final 字段可读但不可写
        public final int finalField = 42;

        // static/transient 字段不参与实例字段索引
        public static int staticField = 7;
        public transient int transientField = 8;

        // 与子类同签名同返回类型的 getValue，用于验证覆写去重保留子类声明
        public String getValue() {
            return "parent";
        }

        // public 实例方法，应进入索引
        public void parentPublic() {
        }

        // public final 实例方法同样允许调用，应进入索引
        public final void parentFinal() {
        }

        // protected/default/private/static 方法均不应进入索引
        protected void parentProtected() {
        }

        void parentDefault() {
        }

        private void parentPrivate() {
        }

        public static void parentStatic() {
        }
    }

    /**
     * 子类夹具：覆盖子类字段遮蔽、构造器可见性、方法覆写与重载。
     */
    static class Child extends Parent {
        // 当前类 private 实例字段可进入索引
        private String childField = "child";

        // 与父类同名字段，应保留子类声明
        public String publicField = "child-public";

        // 构造器覆盖 public/protected/default/private，private 构造器应被排除
        public Child() {
        }

        public Child(int value) {
        }

        protected Child(long value) {
        }

        Child(String value) {
        }

        private Child(double value) {
        }

        // 覆写父类方法，索引中只保留子类声明
        @Override
        public String getValue() {
            return "child";
        }

        // public 实例方法，应进入索引
        public void childPublic() {
        }

        // private/static 方法不应进入索引
        private void childPrivate() {
        }

        public static void childStatic() {
        }

        // 重载方法：同名不同参数，按方法描述符排序，两个都应进入索引
        public int overloaded(int value) {
            return value;
        }

        public int overloaded(String value) {
            return value.length();
        }
    }

    /**
     * 只有 private 构造器的类，用于验证 resolver 返回空列表。
     */
    static class PrivateConstructorOnly {
        private PrivateConstructorOnly() {
        }
    }

    /**
     * 验证字段解析规则：
     * <ol>
     *   <li>三级排序：类层级（子类在前）→ 类型描述符 → 字段名；</li>
     *   <li>static 字段排除；父类 private / transient 实例字段按现行规则纳入索引；</li>
     *   <li>子类同名字段保留子类声明；</li>
     *   <li>final 字段 writable=false。</li>
     * </ol>
     */
    @Test
    void resolveFieldsAppliesByteBeanRules() {
        List<String> names = ByteBeanMemberResolver.resolveFields(Child.class).stream()
                .map(access -> access.field().getName())
                .toList();

        // 第一原则：子类字段 childField / publicField 在前（同为 String，按名称升序）；
        // 第二原则：父类 int 字段（描述符 I）在 String 字段（描述符 Ljava/lang/String;）之前；
        // 第三原则：同类型内按字段名升序。publicField 只出现一次且来自子类。
        assertEquals(List.of(
                "childField",
                "publicField",
                "finalField",
                "protectedField",
                "transientField",
                "defaultField",
                "privateField"
        ), names);

        // static 字段不属于实例成员，排除；父类 private / transient 实例字段应进入索引
        assertFalse(names.contains("staticField"));
        assertTrue(names.contains("privateField"));
        assertTrue(names.contains("transientField"));

        // 同名字段去重后保留子类声明，且子类 public 字段可写
        ByteBeanMemberResolver.resolveFields(Child.class).stream()
                .filter(access -> access.field().getName().equals("publicField"))
                .findFirst()
                .ifPresentOrElse(access -> {
                    assertSame(Child.class, access.field().getDeclaringClass());
                    assertTrue(access.writable());
                }, () -> {
                    throw new AssertionError("publicField should exist");
                });

        // final 字段可读但不可写
        ByteBeanMemberResolver.resolveFields(Child.class).stream()
                .filter(access -> access.field().getName().equals("finalField"))
                .findFirst()
                .ifPresentOrElse(access -> assertFalse(access.writable()), () -> {
                    throw new AssertionError("finalField should exist");
                });
    }

    /**
     * 验证方法解析规则：
     * <ol>
     *   <li>只保留 public 实例方法；</li>
     *   <li>排除 Object/static/private/protected/default 方法；</li>
     *   <li>接口默认方法属于 public 实例方法，纳入索引；</li>
     *   <li>覆写方法只保留子类声明；</li>
     *   <li>按“方法名 + 方法描述符”排序。</li>
     * </ol>
     */
    @Test
    void resolveMethodsAppliesByteBeanRules() {
        var accesses = ByteBeanMemberResolver.resolveMethods(Child.class);
        List<String> names = accesses.stream()
                .map(access -> access.method().getName())
                .toList();

        // 接口默认方法 defaultMethod 也按普通 public 实例方法参与排序
        // overloaded(int) 的描述符排在 overloaded(String) 之前，因此两个 overloaded 相邻
        assertEquals(List.of(
                "childPublic",
                "defaultMethod",
                "getValue",
                "overloaded",
                "overloaded",
                "parentFinal",
                "parentPublic"
        ), names);
        assertTrue(accesses.stream().allMatch(access -> access.invokable()));

        // 接口默认方法属于 ByteBean 方法索引
        assertTrue(names.contains("defaultMethod"));
        // 非 public、static 方法均不进入索引
        assertFalse(names.contains("parentPrivate"));
        assertFalse(names.contains("parentProtected"));
        assertFalse(names.contains("parentDefault"));
        assertFalse(names.contains("parentStatic"));
        assertFalse(names.contains("childPrivate"));
        assertFalse(names.contains("childStatic"));

        // Hutool 原始视图按“返回类型 + 方法名 + 参数类型”去重，保留子类覆写版本
        accesses.stream()
                .filter(access -> access.method().getName().equals("getValue"))
                .findFirst()
                .ifPresentOrElse(access -> assertSame(Child.class, access.method().getDeclaringClass()), () -> {
                    throw new AssertionError("getValue should exist");
                });
    }

    /**
     * 验证目标类本身是接口时，接口自身声明的 public 实例方法可以进入索引。
     */
    @Test
    void resolveMethodsKeepsTargetInterfaceMethods() {
        List<String> names = ByteBeanMemberResolver.resolveMethods(TargetInterface.class).stream()
                .map(access -> access.method().getName())
                .toList();

        assertEquals(List.of("abstractMethod", "defaultMethod"), names);
    }

    /**
     * 验证构造器解析规则：
     * <ol>
     *   <li>排除 private 构造器；</li>
     *   <li>按参数数量升序排列；</li>
     *   <li>相同参数数量按构造器描述符排列；</li>
     *   <li>输出对象均为 invokable=true。</li>
     * </ol>
     */
    @Test
    void resolveConstructorsAppliesByteBeanRules() {
        var accesses = ByteBeanMemberResolver.resolveConstructors(Child.class);
        List<Class<?>[]> parameterTypes = accesses.stream()
                .map(access -> access.constructor().getParameterTypes())
                .toList();

        // Child 中有 4 个非 private 构造器，private(double) 被排除
        assertEquals(4, parameterTypes.size());
        assertArrayEquals(new Class<?>[0], parameterTypes.get(0));
        assertArrayEquals(new Class<?>[]{int.class}, parameterTypes.get(1));
        assertArrayEquals(new Class<?>[]{long.class}, parameterTypes.get(2));
        assertArrayEquals(new Class<?>[]{String.class}, parameterTypes.get(3));
        assertTrue(accesses.stream().allMatch(access -> access.invokable()));
    }

    /**
     * 验证没有任何可访问构造器时，resolver 返回空列表。
     */
    @Test
    void resolveConstructorsReturnsEmptyForPrivateOnlyClass() {
        assertTrue(ByteBeanMemberResolver.resolveConstructors(PrivateConstructorOnly.class).isEmpty());
    }
}
