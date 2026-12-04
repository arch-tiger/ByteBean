package com.github.archtiger.bytebean.core.invoker.field.scenario;

import com.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import com.github.archtiger.bytebean.core.fixtures.field.ParentEntity;
import com.github.archtiger.bytebean.core.fixtures.field.ShadowPrivateChildEntity;
import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 继承场景下的字段访问规则测试（领域功能测试）。
 * <p>
 * 依据 {@code docs/core/FieldInvoker测试用例.md} 与 {@code docs/core/FieldInvoker设计规范.md}，
 * 本类只承担领域职责：跨字段组合的索引空间规则、同名替换规则、两条基础路径的一致性对照。
 * 单个字段的正常读写逐条验证属于完整功能测试，已由 FT-008 ~ FT-048 镜像文件覆盖，此处不再重复。
 * <p>
 * 夹具 {@link ParentEntity} / {@link ChildEntity} / {@link ShadowPrivateChildEntity}
 * 复用 {@code fixtures.field} 共享包，不在测试类内联，符合测试规范第 8 节对夹具归属的要求。
 */
class FieldInheritanceRulesTest {

    /**
     * 父类字段进入统一索引空间：实例字段（含 private 与 transient）参与，static 不参与。
     * <p>
     * 父类 private 随继承可读可写是 README 现行规则，对应用例 FT-045 ~ FT-048；
     * 旧的「父类 private 不进索引」断言已废弃，不得在本类复原。
     */
    @Test
    void testParentFieldsEnterIndex() {
        final List<String> names = ByteBeanMemberResolver.resolveFields(ChildEntity.class).stream()
                .map(access -> access.field().getName())
                .toList();

        assertTrue(names.contains("childField"), "子类 private 字段应进入索引");
        assertTrue(names.contains("protectedField"), "父类 protected 字段应进入索引");
        assertTrue(names.contains("defaultField"), "父类包私有字段应进入索引");
        assertTrue(names.contains("finalField"), "父类 final 字段应进入索引（只读）");
        assertTrue(names.contains("privateField"), "父类 private 字段应随继承进入索引");
        assertTrue(names.contains("parentTransientField"), "父类 transient 字段按普通实例字段处理");
        assertTrue(!names.contains("parentStaticField"), "父类 static 字段不应进入索引");
    }

    /**
     * 子类同名字段替换父类 private 字段：索引空间中该名称只保留一次，且为子类声明。
     * <p>
     * 对应 FT-048 的领域规则侧验证，重点在「唯一性 + 声明类归属」而非单次读写的返回值。
     */
    @Test
    void testParentPrivateSameNameShadowedInIndex() {
        final List<FieldAccessMeta> matches = ByteBeanMemberResolver.resolveFields(ShadowPrivateChildEntity.class)
                .stream()
                .filter(access -> access.field().getName().equals("dupPrivate"))
                .toList();

        assertEquals(1, matches.size(), "同名字段在索引空间中只应出现一次");
        assertEquals(ShadowPrivateChildEntity.class, matches.get(0).field().getDeclaringClass(),
                "应保留子类声明，父类 private 定义被替换");
        assertEquals(int.class, matches.get(0).field().getType(),
                "应保留子类 int 字段，而不是父类 private String 字段");
    }

    /**
     * 字节码路径与 VarHandle 路径在各自声明类字段上的读写行为一致。
     * <p>
     * 依据设计规范：基础 invoker 只管理当前类声明的字段，因此这里用「声明类 + 局部索引」调用，
     * 不把聚合工厂的统一索引传给基础 invoker；实例仍传子类对象，以覆盖父类字段的继承访问。
     */
    @Test
    void testByteCodeAndVarHandlePathsAgreeOnDeclaredFields() {
        final ChildEntity child = new ChildEntity();

        // 子类声明字段 childField：两条路径使用同一个局部索引读写同一实例
        final FieldByteCodeInvoker byteCodeChildInvoker = FieldByteCodeInvoker.of(ChildEntity.class);
        final FieldVarHandleInvoker varHandleChildInvoker = FieldVarHandleInvoker.of(ChildEntity.class);
        assertNotNull(byteCodeChildInvoker, "夹具 C 应能生成字节码访问器");
        assertNotNull(varHandleChildInvoker, "夹具 C 应能创建 Handle 访问器");
        final int childFieldIndex = localIndexOf(ChildEntity.class, "childField");
        assertTrue(childFieldIndex >= 0, "childField 应在子类基础 invoker 的索引空间内");
        byteCodeChildInvoker.set(childFieldIndex, child, "via-bytecode");
        assertEquals("via-bytecode", varHandleChildInvoker.get(childFieldIndex, child),
                "两条路径应读到同一个子类字段值");

        // 父类声明字段 protectedField：基础 invoker 按声明类创建，实例传子类对象
        final FieldByteCodeInvoker byteCodeParentInvoker = FieldByteCodeInvoker.of(ParentEntity.class);
        final FieldVarHandleInvoker varHandleParentInvoker = FieldVarHandleInvoker.of(ParentEntity.class);
        assertNotNull(byteCodeParentInvoker, "夹具 B 应能生成字节码访问器");
        assertNotNull(varHandleParentInvoker, "夹具 B 应能创建 Handle 访问器");
        final int protectedIndex = localIndexOf(ParentEntity.class, "protectedField");
        assertTrue(protectedIndex >= 0, "protectedField 应在父类基础 invoker 的索引空间内");
        byteCodeParentInvoker.setInt(protectedIndex, child, 30);
        assertEquals(30, varHandleParentInvoker.getInt(protectedIndex, child),
                "两条路径应读到同一个父类字段值");

        // 父类 final 字段：两条路径均可读，且均拒绝运行时写入
        final int finalIndex = localIndexOf(ParentEntity.class, "finalField");
        assertEquals(42, byteCodeParentInvoker.getInt(finalIndex, child), "字节码路径应能读取父类 final 字段");
        assertEquals(42, varHandleParentInvoker.getInt(finalIndex, child), "Handle 路径应能读取父类 final 字段");
        assertThrows(IllegalArgumentException.class,
                () -> byteCodeParentInvoker.setInt(finalIndex, child, 100),
                "字节码路径应拦截父类 final 字段写入");
        assertThrows(IllegalArgumentException.class,
                () -> varHandleParentInvoker.setInt(finalIndex, child, 100),
                "Handle 路径应拦截父类 final 字段写入");
    }

    /**
     * 计算字段在声明类基础 invoker 中的局部索引。
     *
     * <p>基础 invoker 只管理当前类声明的字段，索引从 0 连续分配，顺序与 resolver 输出一致；
     * 这里沿用相同顺序定位字段，避免把聚合工厂的统一索引误传给基础 invoker。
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
