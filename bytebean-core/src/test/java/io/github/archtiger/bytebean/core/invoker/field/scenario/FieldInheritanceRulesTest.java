package io.github.archtiger.bytebean.core.invoker.field.scenario;

import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ParentEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ShadowPrivateChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ShadowPrivateParentEntity;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 字段继承规则测试（DF-001 ~ DF-003）。
 * <p>
 * 只验证继承链索引归属、同名替换与两条基础路径的一致性；单个字段的单次读写由 FT 覆盖。
 * 夹具 {@link ParentEntity} / {@link ChildEntity} / {@link ShadowPrivateChildEntity}
 * 复用 {@code fixtures.field} 共享包，不在测试类内联。
 */
class FieldInheritanceRulesTest {

    /**
     * DF-001：继承链实例字段进入统一索引空间，static 字段不参与。
     */
    @Test
    void df001_inheritedInstanceFieldsEnterUnifiedIndex() {
        final List<String> names = ByteBeanMemberResolver.resolveFields(ChildEntity.class).stream()
                .map(access -> access.field().getName())
                .toList();
        final String[] included = {
                "childField", "protectedField", "defaultField",
                "finalField", "privateField", "parentTransientField"
        };
        for (String name : included) {
            assertTrue(names.contains(name), name + " 应进入统一索引空间");
        }
        assertFalse(names.contains("parentStaticField"), "static 字段不应进入统一索引空间");
        assertEquals(2, names.stream().filter("publicField"::equals).count(),
                "父子同名字段应全部保留，各占一项");
        assertEquals(ChildEntity.class, ByteBeanMemberResolver.resolveFields(ChildEntity.class).stream()
                .filter(access -> access.field().getName().equals("publicField"))
                .findFirst().orElseThrow().field().getDeclaringClass(), "同名字段子类声明应排在前面");

        final FieldAccessors accessors = FieldAccessors.of(ChildEntity.class).orElseThrow();
        for (String name : included) {
            assertTrue(accessors.getterIndexOfName(name) >= 0, name + " 应可查询到 getter 索引");
        }
        assertEquals(-1, accessors.getterIndexOfName("parentStaticField"), "static 字段查询应返回 -1");
    }

    /**
     * DF-002：子类与父类同名字段并存，父子各占一个索引，按名查询命中子类、按字段对象可命中父类。
     */
    @Test
    void df002_parentPrivateSameNameShadowedInIndex() {
        final List<FieldAccessMeta> matches = ByteBeanMemberResolver.resolveFields(ShadowPrivateChildEntity.class)
                .stream()
                .filter(access -> access.field().getName().equals("dupPrivate"))
                .toList();

        assertEquals(2, matches.size(), "父子同名字段应各占一项");
        assertEquals(ShadowPrivateChildEntity.class, matches.get(0).field().getDeclaringClass(),
                "子类声明应排在父类声明之前");
        assertEquals(int.class, matches.get(0).field().getType(), "子类声明应为 int 字段");
        assertEquals(ShadowPrivateParentEntity.class, matches.get(1).field().getDeclaringClass(),
                "父类声明应保留在索引中");
        assertEquals(String.class, matches.get(1).field().getType(), "父类声明应为 String 字段");

        final FieldAccessors accessors =
                FieldAccessors.of(ShadowPrivateChildEntity.class).orElseThrow();
        final int getterIndex = accessors.getterIndexOfName("dupPrivate");
        assertTrue(getterIndex >= 0, "dupPrivate getter 索引应有效");
        assertEquals(getterIndex, accessors.setterIndexOfName("dupPrivate"),
                "同名可写字段的 getter / setter 索引应一致");

        try {
            final Field parentField = ShadowPrivateParentEntity.class.getDeclaredField("dupPrivate");
            final int parentIndex = accessors.getterIndexOfField(parentField);
            assertTrue(parentIndex >= 0, "父类同名字段应有有效索引");
            assertNotEquals(getterIndex, parentIndex, "父子同名字段索引应不同");
            assertEquals("parent-private-dup", accessors.get(parentIndex, new ShadowPrivateChildEntity()));
        } catch (NoSuchFieldException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * DF-003：字节码路径与 VarHandle 路径在继承链声明字段上保持一致。
     * <p>
     * 基础 invoker 只管理声明类字段，因此使用「声明类 + 局部索引」，不传聚合层统一索引。
     */
    @Test
    void df003_byteCodeAndVarHandlePathsAgreeOnDeclaredFields() {
        final ChildEntity child = new ChildEntity();

        final FieldInvoker byteCodeChildInvoker = FieldByteCodeInvoker.of(ChildEntity.class).orElse(null);
        final FieldVarHandleInvoker varHandleChildInvoker = FieldVarHandleInvoker.of(ChildEntity.class).orElse(null);
        assertNotNull(byteCodeChildInvoker, "夹具 C 应能生成字节码访问器");
        assertNotNull(varHandleChildInvoker, "夹具 C 应能创建 Handle 访问器");
        final int childFieldIndex = localIndexOf(ChildEntity.class, "childField");
        assertTrue(childFieldIndex >= 0, "childField 应在子类基础 invoker 的索引空间内");
        byteCodeChildInvoker.set(childFieldIndex, child, "via-bytecode");
        assertEquals("via-bytecode", varHandleChildInvoker.get(childFieldIndex, child),
                "两条路径应读取同一个子类字段值");

        final FieldInvoker byteCodeParentInvoker = FieldByteCodeInvoker.of(ParentEntity.class).orElse(null);
        final FieldVarHandleInvoker varHandleParentInvoker = FieldVarHandleInvoker.of(ParentEntity.class).orElse(null);
        assertNotNull(byteCodeParentInvoker, "夹具 B 应能生成字节码访问器");
        assertNotNull(varHandleParentInvoker, "夹具 B 应能创建 Handle 访问器");
        final int protectedIndex = localIndexOf(ParentEntity.class, "protectedField");
        assertTrue(protectedIndex >= 0, "protectedField 应在父类基础 invoker 的索引空间内");
        byteCodeParentInvoker.setInt(protectedIndex, child, 30);
        assertEquals(30, varHandleParentInvoker.getInt(protectedIndex, child),
                "两条路径应读取同一个父类字段值");

        final int finalIndex = localIndexOf(ParentEntity.class, "finalField");
        assertEquals(42, byteCodeParentInvoker.getInt(finalIndex, child), "字节码路径应能读取父类 final 字段");
        assertEquals(42, varHandleParentInvoker.getInt(finalIndex, child), "Handle 路径应能读取父类 final 字段");
        assertThrows(IllegalArgumentException.class,
                () -> byteCodeParentInvoker.setInt(finalIndex, child, 100),
                "字节码路径应拦截父类 final 字段写入");
        // Handle 路径不做可写性校验，写 final 字段由 VarHandle.set 自然抛 UnsupportedOperationException
        assertThrows(UnsupportedOperationException.class,
                () -> varHandleParentInvoker.setInt(finalIndex, child, 100),
                "Handle 路径由 JDK 拦截父类 final 字段写入");
    }

    /**
     * 计算字段在声明类基础 invoker 中的局部索引。
     *
     * <p>基础 invoker 只管理当前类声明的字段，索引从 0 连续分配，顺序与 resolver 输出一致；
     * 这里沿用相同顺序定位字段，避免把聚合层统一索引误传给基础 invoker。
     *
     * @param declaringClass 字段的实际声明类
     * @param fieldName      字段名
     * @return 字段在声明类基础 invoker 中的局部索引；字段不参与索引时为 -1
     */
    private static int localIndexOf(Class<?> declaringClass, String fieldName) {
        final List<FieldAccessMeta> declaredFields = ByteBeanMemberResolver.resolveFields(declaringClass).stream()
                .filter(e -> e.field().getDeclaringClass() == declaringClass)
                .toList();
        for (int i = 0; i < declaredFields.size(); i++) {
            if (declaredFields.get(i).field().getName().equals(fieldName)) {
                return i;
            }
        }
        return -1;
    }
}
