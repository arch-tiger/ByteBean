package io.github.archtiger.bytebean.core.support.resolver;

import io.github.archtiger.bytebean.core.fixtures.field.LargeFieldsEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverChildEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeepChildEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverParentEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverPrivateConstructorOnlyEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverTargetInterfaceFixture;
import io.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.model.MethodAccessMeta;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ByteBeanMemberResolver} 完整功能测试（FT-001 ~ FT-010）。
 * <p>
 * 依据 docs/core/测试用例/ByteBeanMemberResolver测试用例.md 逐条验证字段、方法与构造器的准入、
 * 过滤、排序与元数据标记；规则来源为 README.md「成员访问范围说明」。
 */
class ByteBeanMemberResolverTest {

    /**
     * FT-001：字段规则解析。
     * <p>
     * 三级排序为类层级 → 类型描述符 → 字段名；static 排除，父类 private / transient 收录，
     * 父子同名字段全部保留，final 只读。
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
                "privateField",
                "publicField"
        ), names);

        // static 不属于实例成员；父类 private / transient 按可访问实例字段进入索引。
        assertFalse(names.contains("staticField"));
        assertTrue(names.contains("privateField"));
        assertTrue(names.contains("transientField"));

        // 父子同名字段全部保留，子类声明排在父类声明之前。
        List<FieldAccessMeta> publicFields = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class).stream()
                .filter(access -> access.field().getName().equals("publicField"))
                .toList();
        assertEquals(2, publicFields.size());
        assertSame(ResolverChildEntity.class, publicFields.get(0).field().getDeclaringClass());
        assertTrue(publicFields.get(0).writable());
        assertSame(ResolverParentEntity.class, publicFields.get(1).field().getDeclaringClass());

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
     * 所有权限的实例方法全部进入索引，仅排除 static 与 Object / Record 声明方法；父子同签名方法全部保留。
     */
    @Test
    void resolveMethodsAppliesByteBeanRules() {
        var accesses = ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class);
        List<String> names = accesses.stream()
                .map(access -> access.method().getName())
                .toList();

        // 按“类层级 → 方法名 → 描述符”排序；全部权限的实例方法均进入索引。
        assertEquals(List.of(
                "childPrivate",
                "childPublic",
                "getValue",
                "overloaded",
                "overloaded",
                "getValue",
                "parentDefault",
                "parentFinal",
                "parentPrivate",
                "parentProtected",
                "parentPublic",
                "defaultMethod"
        ), names);
        assertTrue(accesses.stream().allMatch(access -> access.invokable()));

        // 接口默认方法与 private / protected / 包私有实例方法均应进入索引。
        assertTrue(names.contains("defaultMethod"));
        assertTrue(names.contains("childPrivate"));
        assertTrue(names.contains("parentPrivate"));
        assertTrue(names.contains("parentProtected"));
        assertTrue(names.contains("parentDefault"));

        // static 与 Object / Record 声明方法不进入索引。
        assertFalse(names.contains("parentStatic"));
        assertFalse(names.contains("childStatic"));
        assertFalse(names.contains("toString"));

        // 父子同签名方法全部保留，子类声明排在父类声明之前。
        List<MethodAccessMeta> getValueMethods = accesses.stream()
                .filter(access -> access.method().getName().equals("getValue"))
                .toList();
        assertEquals(2, getValueMethods.size());
        assertSame(ResolverChildEntity.class, getValueMethods.get(0).method().getDeclaringClass());
        assertSame(ResolverParentEntity.class, getValueMethods.get(1).method().getDeclaringClass());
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
     * 当前类所有权限的构造器全部进入索引；排序按参数数量 → 描述符。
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

    /**
     * FT-006：同名字段与同签名方法的并存结论。
     * <p>
     * 父子同名字段与同签名覆写方法全部保留，子类声明排在父类声明之前，同一成员对象仅出现一次。
     */
    @Test
    void resolveKeepsChildDeclarationForSameNameMembers() {
        List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class);
        List<FieldAccessMeta> publicFields = fields.stream()
                .filter(access -> access.field().getName().equals("publicField"))
                .toList();
        assertEquals(2, publicFields.size());
        assertSame(ResolverChildEntity.class, publicFields.get(0).field().getDeclaringClass());
        assertSame(ResolverParentEntity.class, publicFields.get(1).field().getDeclaringClass());

        List<MethodAccessMeta> methods = ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class);
        List<MethodAccessMeta> getValueMethods = methods.stream()
                .filter(access -> access.method().getName().equals("getValue"))
                .toList();
        assertEquals(2, getValueMethods.size());
        assertSame(ResolverChildEntity.class, getValueMethods.get(0).method().getDeclaringClass());
        assertSame(ResolverParentEntity.class, getValueMethods.get(1).method().getDeclaringClass());
    }

    /**
     * FT-007：字段清单排序约定。
     * <p>
     * 连续两次解析顺序一致；顺序由类层级、类型描述符、字段名依次决定，名称不重复且不遗漏。
     */
    @Test
    void resolveFieldsOrderIsStableAndSorted() {
        List<FieldAccessMeta> first = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class);
        List<FieldAccessMeta> second = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class);

        assertEquals(fieldSignatures(first), fieldSignatures(second));

        // 按排序键重排后应与解析结果一致，避免仅验证“两次相同”却漏掉排序键错误。
        Comparator<FieldAccessMeta> expectedOrder = Comparator
                .comparingInt((FieldAccessMeta access) ->
                        declaringDepth(ResolverChildEntity.class, access.field().getDeclaringClass()))
                .thenComparing(access -> Type.getDescriptor(access.field().getType()))
                .thenComparing(access -> access.field().getName());
        assertEquals(fieldSignatures(first), fieldSignatures(first.stream().sorted(expectedOrder).toList()));

        List<String> names = first.stream().map(access -> access.field().getName()).toList();
        assertEquals(8, names.size());
        assertEquals(7, new HashSet<>(names).size());
        assertEquals(Set.of("childField", "publicField", "finalField", "protectedField",
                "transientField", "defaultField", "privateField"), new HashSet<>(names));
    }

    /**
     * FT-008：方法与构造器清单排序约定。
     * <p>
     * 连续两次解析顺序一致；方法按类层级 → 名称 → 描述符、构造器按参数数量 → 描述符排序，无参构造器位于首位。
     */
    @Test
    void resolveMethodsAndConstructorsOrderIsStableAndSorted() {
        List<MethodAccessMeta> methods = ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class);
        List<MethodAccessMeta> methodsAgain = ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class);
        assertEquals(methodSignatures(methods), methodSignatures(methodsAgain));

        Comparator<MethodAccessMeta> methodOrder = Comparator
                .comparingInt((MethodAccessMeta access) ->
                        declaringDepth(ResolverChildEntity.class, access.method().getDeclaringClass()))
                .thenComparing(access -> access.method().getName())
                .thenComparing(access -> Type.getMethodDescriptor(access.method()));
        assertEquals(methodSignatures(methods), methodSignatures(methods.stream().sorted(methodOrder).toList()));

        List<ConstructorAccessMeta> constructors = ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class);
        List<ConstructorAccessMeta> constructorsAgain = ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class);
        assertEquals(constructorSignatures(constructors), constructorSignatures(constructorsAgain));

        Comparator<ConstructorAccessMeta> constructorOrder = Comparator
                .comparingInt((ConstructorAccessMeta access) -> access.constructor().getParameterCount())
                .thenComparing(access -> Type.getConstructorDescriptor(access.constructor()));
        assertEquals(constructorSignatures(constructors),
                constructorSignatures(constructors.stream().sorted(constructorOrder).toList()));
        assertEquals(0, constructors.get(0).constructor().getParameterCount());
    }

    /**
     * FT-009：同一目标类型重复解析一致性。
     * <p>
     * 穿插解析其他目标类后，同一类的成员集合、顺序与元数据标识不变，两类清单互不串场。
     */
    @Test
    void repeatedResolveKeepsSameMembersAndMetadata() {
        List<String> fieldsBefore = fieldSignatures(ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class));
        List<String> methodsBefore = methodSignatures(ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class));
        List<String> constructorsBefore = constructorSignatures(
                ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class));

        ByteBeanMemberResolver.resolveFields(ResolverPrivateConstructorOnlyEntity.class);
        ByteBeanMemberResolver.resolveMethods(ResolverPrivateConstructorOnlyEntity.class);
        ByteBeanMemberResolver.resolveConstructors(ResolverPrivateConstructorOnlyEntity.class);

        assertEquals(fieldsBefore, fieldSignatures(ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class)));
        assertEquals(methodsBefore, methodSignatures(ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class)));
        assertEquals(constructorsBefore, constructorSignatures(
                ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class)));

        // 另一目标类清单只含自身声明成员，不混入前一次解析结果。
        assertTrue(ByteBeanMemberResolver.resolveFields(ResolverPrivateConstructorOnlyEntity.class).isEmpty());
        assertTrue(ByteBeanMemberResolver.resolveMethods(ResolverPrivateConstructorOnlyEntity.class).isEmpty());
        List<ConstructorAccessMeta> otherConstructors =
                ByteBeanMemberResolver.resolveConstructors(ResolverPrivateConstructorOnlyEntity.class);
        assertEquals(1, otherConstructors.size());
        assertSame(ResolverPrivateConstructorOnlyEntity.class,
                otherConstructors.get(0).constructor().getDeclaringClass());
    }

    /**
     * FT-010：深层继承与大量成员的解析完整性。
     * <p>
     * 三层继承链每层可访问成员均被收录，父子同名 / 同签名成员各占一项；大规模类型的清单规模与准入结论一致。
     */
    @Test
    void resolveKeepsAllMembersAcrossHierarchyAndLargeType() {
        List<FieldAccessMeta> deepFields = ByteBeanMemberResolver.resolveFields(ResolverDeepChildEntity.class);
        assertEquals(12, deepFields.size());
        assertEquals(10, deepFields.stream().map(access -> access.field().getName()).distinct().count());
        assertEquals(Set.of("deepChildField", "publicField", "deepCounter", "deepFinalField",
                        "childField", "protectedField", "defaultField", "privateField",
                        "finalField", "transientField"),
                new HashSet<>(deepFields.stream().map(access -> access.field().getName()).toList()));
        assertTrue(deepFields.stream().anyMatch(access ->
                access.field().getDeclaringClass() == ResolverParentEntity.class));
        assertTrue(deepFields.stream().anyMatch(access ->
                access.field().getDeclaringClass() == ResolverChildEntity.class));
        assertTrue(deepFields.stream().anyMatch(access ->
                access.field().getDeclaringClass() == ResolverDeepChildEntity.class));
        List<FieldAccessMeta> publicFields = deepFields.stream()
                .filter(access -> access.field().getName().equals("publicField"))
                .toList();
        assertEquals(3, publicFields.size());
        assertSame(ResolverDeepChildEntity.class, publicFields.get(0).field().getDeclaringClass());
        assertFalse(deepFields.stream().anyMatch(access -> access.field().getName().equals("deepStaticField")));

        List<MethodAccessMeta> deepMethods = ByteBeanMemberResolver.resolveMethods(ResolverDeepChildEntity.class);
        assertEquals(16, deepMethods.size());
        assertEquals(14, methodSignatures(deepMethods).stream().distinct().count());
        assertTrue(deepMethods.stream().anyMatch(access ->
                access.method().getDeclaringClass() == ResolverParentEntity.class));
        assertTrue(deepMethods.stream().anyMatch(access ->
                access.method().getDeclaringClass() == ResolverChildEntity.class));
        assertTrue(deepMethods.stream().anyMatch(access ->
                access.method().getDeclaringClass() == ResolverDeepChildEntity.class));
        List<MethodAccessMeta> getValueMethods = deepMethods.stream()
                .filter(access -> access.method().getName().equals("getValue"))
                .toList();
        assertEquals(3, getValueMethods.size());
        assertSame(ResolverDeepChildEntity.class, getValueMethods.get(0).method().getDeclaringClass());
        assertFalse(deepMethods.stream().anyMatch(access -> access.method().getName().equals("deepStatic")));

        List<ConstructorAccessMeta> deepConstructors =
                ByteBeanMemberResolver.resolveConstructors(ResolverDeepChildEntity.class);
        assertEquals(4, deepConstructors.size());
        assertEquals(4, constructorSignatures(deepConstructors).stream().distinct().count());
        assertTrue(deepConstructors.stream().allMatch(access ->
                access.constructor().getDeclaringClass() == ResolverDeepChildEntity.class && access.invokable()));
        assertArrayEquals(new Class<?>[0], deepConstructors.get(0).constructor().getParameterTypes());
        assertArrayEquals(new Class<?>[]{int.class}, deepConstructors.get(1).constructor().getParameterTypes());
        assertArrayEquals(new Class<?>[]{long.class}, deepConstructors.get(2).constructor().getParameterTypes());
        assertArrayEquals(new Class<?>[]{String.class}, deepConstructors.get(3).constructor().getParameterTypes());

        List<FieldAccessMeta> largeFields = ByteBeanMemberResolver.resolveFields(LargeFieldsEntity.class);
        assertEquals(1000, largeFields.size());
        assertEquals(1000, largeFields.stream().map(access -> access.field().getName()).distinct().count());
        assertTrue(largeFields.stream().allMatch(access ->
                access.writable() && access.field().getDeclaringClass() == LargeFieldsEntity.class));
        assertTrue(ByteBeanMemberResolver.resolveMethods(LargeFieldsEntity.class).isEmpty());
        List<ConstructorAccessMeta> largeConstructors = ByteBeanMemberResolver.resolveConstructors(LargeFieldsEntity.class);
        assertEquals(1, largeConstructors.size());
        assertSame(LargeFieldsEntity.class, largeConstructors.get(0).constructor().getDeclaringClass());
    }

    /** 把字段元数据映射为含声明类、类型描述符与可写标识的比较键。 */
    private static List<String> fieldSignatures(List<FieldAccessMeta> accesses) {
        return accesses.stream()
                .map(access -> access.field().getDeclaringClass().getName()
                        + "|" + Type.getDescriptor(access.field().getType())
                        + "|" + access.field().getName()
                        + "|writable=" + access.writable())
                .toList();
    }

    /** 把方法元数据映射为含名称、描述符与可调用标识的比较键。 */
    private static List<String> methodSignatures(List<MethodAccessMeta> accesses) {
        return accesses.stream()
                .map(access -> access.method().getName()
                        + "|" + Type.getMethodDescriptor(access.method())
                        + "|invokable=" + access.invokable())
                .toList();
    }

    /** 把构造器元数据映射为含参数数量、描述符与可调用标识的比较键。 */
    private static List<String> constructorSignatures(List<ConstructorAccessMeta> accesses) {
        return accesses.stream()
                .map(access -> access.constructor().getParameterCount()
                        + "|" + Type.getConstructorDescriptor(access.constructor())
                        + "|invokable=" + access.invokable())
                .toList();
    }

    /** 计算声明类相对目标类的继承深度，用于验证字段排序的类层级维度。 */
    private static int declaringDepth(Class<?> targetClass, Class<?> declaringClass) {
        int depth = 0;
        for (Class<?> current = targetClass; current != null && current != declaringClass; current = current.getSuperclass()) {
            depth++;
        }
        return depth;
    }
}
