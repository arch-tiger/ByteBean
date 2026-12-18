package io.github.archtiger.bytebean.core.internal.support.resolver;

import io.github.archtiger.bytebean.core.ReflectUtil;
import io.github.archtiger.bytebean.core.fixtures.field.LargeFieldsEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.FieldRankChildEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.FieldTypeRankEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverChildEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeepChildEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverParentEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverPrivateConstructorOnlyEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverSyntheticEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverTargetInterfaceFixture;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.model.MethodAccessMeta;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ByteBeanMemberResolver} 完整功能测试（FT-001 ~ FT-014）。
 * <p>
 * 预期：字段按「子类声明在前、父类声明在后、
 * 同类内可写性 → 字段类型 → 视图顺序」入索引；方法、构造器按「子类声明在前、父类声明在后、同类内视图顺序」
 * 入索引；synthetic 放开且 final 只读。
 */
class ByteBeanMemberResolverTest {

    /**
     * FT-001：字段准入、final 只读、static 排除与 synthetic 入索引。
     */
    @Test
    void ft001ResolveFieldsHonorsAdmissionAndMetadata() {
        List<FieldAccessMeta> childFields = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class);
        assertEquals(List.of(
                "childField",
                "publicField",
                "protectedField",
                "transientField",
                "publicField",
                "defaultField",
                "privateField",
                "finalField"
        ), childFields.stream().map(access -> access.field().getName()).toList());
        assertEquals(List.of(
                ResolverChildEntity.class,
                ResolverChildEntity.class,
                ResolverParentEntity.class,
                ResolverParentEntity.class,
                ResolverParentEntity.class,
                ResolverParentEntity.class,
                ResolverParentEntity.class,
                ResolverParentEntity.class
        ), childFields.stream().map(access -> access.field().getDeclaringClass()).toList());
        assertTrue(childFields.stream().noneMatch(access -> access.field().getName().equals("staticField")));
        assertTrue(childFields.stream().allMatch(access ->
                access.field().getName().equals("finalField") == !access.writable()));

        Class<?> innerClass = ResolverSyntheticEntity.InnerEntity.class;
        List<FieldAccessMeta> syntheticFields = ByteBeanMemberResolver.resolveFields(innerClass);
        assertTrue(syntheticFields.stream().anyMatch(access -> access.field().getName().equals("this$0")),
                "synthetic 字段 this$0 应进入索引");
        assertTrue(syntheticFields.stream().anyMatch(access -> access.field().getName().equals("x")));
        FieldAccessMeta outerReference = syntheticFields.stream()
                .filter(access -> access.field().getName().equals("this$0"))
                .findFirst()
                .orElseThrow();
        assertTrue(outerReference.field().isSynthetic());
        assertFalse(outerReference.writable(), "this$0 同时为 final，按 final 只读");
        assertTrue(syntheticFields.stream()
                .filter(access -> access.field().getName().equals("x"))
                .allMatch(FieldAccessMeta::writable));
    }

    /**
     * FT-002：方法准入、static / Object 排除、synthetic 与桥接放开、同签名去重。
     */
    @Test
    void ft002ResolveMethodsHonorsAdmissionAndMetadata() {
        List<MethodAccessMeta> childMethods = ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class);
        List<String> childDeclaredNames = childMethods.stream()
                .filter(access -> access.method().getDeclaringClass() == ResolverChildEntity.class)
                .map(access -> access.method().getName())
                .toList();
        assertEquals(declaredMethodNames(ResolverChildEntity.class), childDeclaredNames);
        List<String> parentDeclaredNames = childMethods.stream()
                .filter(access -> access.method().getDeclaringClass() == ResolverParentEntity.class)
                .map(access -> access.method().getName())
                .toList();
        // 父类 getValue 与子类签名相同，按签名去重后不再出现在子类的解析结果中
        assertEquals(declaredMethodNames(ResolverParentEntity.class).stream()
                .filter(name -> !name.equals("getValue"))
                .toList(), parentDeclaredNames);
        assertTrue(childMethods.stream().allMatch(MethodAccessMeta::invokable));
        assertTrue(childMethods.stream().anyMatch(access -> access.method().getName().equals("defaultMethod")),
                "接口默认方法应进入索引");
        assertTrue(childMethods.stream().noneMatch(access -> access.method().getName().equals("childStatic")));
        assertTrue(childMethods.stream().noneMatch(access -> access.method().getName().equals("parentStatic")));
        assertTrue(childMethods.stream().noneMatch(access -> access.method().getName().equals("toString")));
        List<Method> valueMethods = childMethods.stream()
                .map(MethodAccessMeta::method)
                .filter(method -> method.getName().equals("getValue"))
                .toList();
        assertEquals(1, valueMethods.size(), "同签名方法只保留子类声明");
        assertEquals(ResolverChildEntity.class, valueMethods.get(0).getDeclaringClass());

        List<MethodAccessMeta> syntheticMethods =
                ByteBeanMemberResolver.resolveMethods(ResolverSyntheticEntity.InnerEntity.class);
        assertTrue(syntheticMethods.stream().anyMatch(access -> access.method().isBridge()),
                "泛型覆写产生的桥接方法应进入索引");
        assertTrue(syntheticMethods.stream().anyMatch(access -> access.method().isSynthetic()),
                "synthetic 方法应进入索引");
        assertTrue(syntheticMethods.stream().allMatch(MethodAccessMeta::invokable));
    }

    /**
     * FT-003：接口目标类型的抽象方法与默认方法均可索引。
     * <p>
     * 不锁定二者先后：同类内顺序取反射视图，接口方法顺序随 JVM 变化（规范 §3.2「视图顺序」）。
     */
    @Test
    void ft003ResolveMethodsForInterfaceTarget() {
        List<MethodAccessMeta> methods =
                ByteBeanMemberResolver.resolveMethods(ResolverTargetInterfaceFixture.class);
        assertEquals(2, methods.size());
        assertEquals(Set.of("abstractMethod", "defaultMethod"),
                new HashSet<>(methods.stream().map(access -> access.method().getName()).toList()));
        assertTrue(methods.stream().allMatch(MethodAccessMeta::invokable));
        assertTrue(methods.stream().noneMatch(access -> access.method().getDeclaringClass() == Object.class));
    }

    /**
     * FT-004：构造器仅取目标类声明，按视图顺序排列。
     */
    @Test
    void ft004ResolveConstructorsFollowViewOrder() {
        List<ConstructorAccessMeta> constructors =
                ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class);
        assertEquals(ReflectUtil.getConstructors(ResolverChildEntity.class).stream()
                .map(constructor -> Arrays.asList(constructor.getParameterTypes()))
                .toList(), constructors.stream()
                .map(access -> Arrays.asList(access.constructor().getParameterTypes()))
                .toList());
        assertTrue(constructors.stream().allMatch(ConstructorAccessMeta::invokable));
    }

    /**
     * FT-005：仅 private 无参构造器仍进入索引。
     */
    @Test
    void ft005ResolvePrivateOnlyConstructor() {
        List<ConstructorAccessMeta> constructors =
                ByteBeanMemberResolver.resolveConstructors(ResolverPrivateConstructorOnlyEntity.class);
        assertEquals(1, constructors.size());
        assertArrayEquals(new Class<?>[0], constructors.get(0).constructor().getParameterTypes());
        assertTrue(constructors.get(0).invokable());
        assertEquals(0, constructors.get(0).constructor().getParameterCount());
    }

    /**
     * FT-006：同名字段两份都保留，同签名方法只保留子类声明，反射对象不重复。
     */
    @Test
    void ft006SameNameFieldsKeptAndSameSignatureMethodsDeduped() {
        List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class);
        assertEquals(2, fields.stream().filter(access -> access.field().getName().equals("publicField")).count());
        assertEquals(ResolverChildEntity.class, fields.stream()
                .filter(access -> access.field().getName().equals("publicField"))
                .findFirst().orElseThrow().field().getDeclaringClass());
        assertEquals(fields.size(), fields.stream().map(access -> access.field()).distinct().count());

        List<MethodAccessMeta> methods = ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class);
        assertEquals(1, methods.stream().filter(access -> access.method().getName().equals("getValue")).count());
        assertEquals(ResolverChildEntity.class, methods.stream()
                .filter(access -> access.method().getName().equals("getValue"))
                .findFirst().orElseThrow().method().getDeclaringClass());
        assertEquals(methods.size(), methods.stream().map(access -> access.method()).distinct().count());
    }

    /**
     * FT-007：字段清单重复解析稳定，大规模字段完整无重复，空清单稳定为空。
     */
    @Test
    void ft007FieldListsAreStableAndComplete() {
        List<FieldAccessMeta> first = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class);
        List<FieldAccessMeta> second = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class);
        assertEquals(fieldSignatures(first), fieldSignatures(second));

        List<FieldAccessMeta> large = ByteBeanMemberResolver.resolveFields(LargeFieldsEntity.class);
        assertEquals(1000, large.size());
        assertEquals(1000, large.stream().map(access -> access.field()).distinct().count());
        assertEquals(1000, large.stream().map(access -> access.field().getName()).distinct().count());
        assertTrue(large.stream().allMatch(FieldAccessMeta::writable));

        assertTrue(ByteBeanMemberResolver.resolveFields(Object.class).isEmpty());
        assertTrue(ByteBeanMemberResolver.resolveFields(Object.class).isEmpty());
    }

    /**
     * FT-008：方法与构造器清单按视图顺序重复解析一致。
     */
    @Test
    void ft008MethodAndConstructorListsAreStableAndOrdered() {
        List<MethodAccessMeta> methods = ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class);
        assertEquals(methodSignatures(methods),
                methodSignatures(ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class)));
        assertEquals(declaredMethodNames(ResolverChildEntity.class),
                methods.stream()
                        .filter(access -> access.method().getDeclaringClass() == ResolverChildEntity.class)
                        .map(access -> access.method().getName())
                        .toList());

        List<ConstructorAccessMeta> constructors =
                ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class);
        assertEquals(constructorSignatures(constructors),
                constructorSignatures(ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class)));
        assertEquals(List.of(ResolverChildEntity.class), constructors.stream()
                .map(access -> access.constructor().getDeclaringClass()).distinct().toList());
        assertEquals(ReflectUtil.getConstructors(ResolverChildEntity.class), constructors.stream()
                .map(ConstructorAccessMeta::constructor).toList());
    }

    /**
     * FT-009：交错解析不同目标类后，同一目标类的清单不串场。
     */
    @Test
    void ft009InterleavedResolvesStayIndependent() {
        for (int round = 0; round < 3; round++) {
            List<String> childFields = fieldSignatures(ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class));
            List<String> childMethods = methodSignatures(ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class));
            List<String> childConstructors =
                    constructorSignatures(ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class));

            assertTrue(ByteBeanMemberResolver.resolveFields(ResolverPrivateConstructorOnlyEntity.class).isEmpty());
            assertTrue(ByteBeanMemberResolver.resolveMethods(ResolverPrivateConstructorOnlyEntity.class).isEmpty());
            assertEquals(1, ByteBeanMemberResolver
                    .resolveConstructors(ResolverPrivateConstructorOnlyEntity.class).size());

            assertEquals(childFields, fieldSignatures(ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class)));
            assertEquals(childMethods, methodSignatures(ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class)));
            assertEquals(childConstructors, constructorSignatures(
                    ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class)));
        }
    }

    /**
     * FT-010：三层继承链每层成员完整收录，构造器仅含目标类自身声明。
     */
    @Test
    void ft010DeepHierarchyIsComplete() {
        List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(ResolverDeepChildEntity.class);
        assertEquals(12, fields.size());
        assertEquals(Set.of("deepChildField", "publicField", "deepCounter", "deepFinalField",
                "childField", "protectedField", "defaultField", "privateField",
                "finalField", "transientField"), fieldNames(fields));
        assertEquals(3, fields.stream().filter(access -> access.field().getName().equals("publicField")).count());
        assertEquals(List.of(
                ResolverDeepChildEntity.class,
                ResolverChildEntity.class,
                ResolverParentEntity.class
        ), fields.stream()
                .filter(access -> access.field().getName().equals("publicField"))
                .map(access -> access.field().getDeclaringClass())
                .toList());
        assertTrue(fields.stream().noneMatch(access -> access.field().getName().equals("deepStaticField")));

        List<MethodAccessMeta> methods = ByteBeanMemberResolver.resolveMethods(ResolverDeepChildEntity.class);
        assertEquals(1, methods.stream().filter(access -> access.method().getName().equals("getValue")).count());
        assertEquals(List.of(ResolverDeepChildEntity.class), methods.stream()
                .filter(access -> access.method().getName().equals("getValue"))
                .map(access -> access.method().getDeclaringClass())
                .toList());
        assertTrue(methods.stream().anyMatch(access -> access.method().getName().equals("deepPublic")));
        assertTrue(methods.stream().anyMatch(access -> access.method().getName().equals("childPublic")));
        assertTrue(methods.stream().anyMatch(access -> access.method().getName().equals("parentPublic")));
        assertTrue(methods.stream().noneMatch(access -> access.method().getName().equals("deepStatic")));

        List<ConstructorAccessMeta> constructors =
                ByteBeanMemberResolver.resolveConstructors(ResolverDeepChildEntity.class);
        assertEquals(4, constructors.size());
        assertTrue(constructors.stream().allMatch(access ->
                access.constructor().getDeclaringClass() == ResolverDeepChildEntity.class
                        && access.invokable()));
        assertEquals(4, constructors.stream().map(access -> access.constructor()).distinct().count());
    }

    // 视图顺序基准：同类内「声明的实例方法」在 JDK 反射加载快照中的相对顺序（接口默认方法声明类是接口，不在此段）
    private static List<String> declaredMethodNames(Class<?> declaringClass) {
        return Arrays.stream(declaringClass.getDeclaredMethods())
                .filter(method -> !Modifier.isStatic(method.getModifiers()))
                .map(Method::getName)
                .toList();
    }

    /** 字段清单的稳定比较键：声明类、字段对象、可写标识。 */
    private static List<String> fieldSignatures(List<FieldAccessMeta> accesses) {
        return accesses.stream()
                .map(access -> access.field().getDeclaringClass().getName()
                        + "|" + access.field().getName()
                        + "|" + access.field().getType().getName()
                        + "|writable=" + access.writable())
                .toList();
    }

    /** 方法清单的稳定比较键：声明类、方法签名与可调用标识。 */
    private static List<String> methodSignatures(List<MethodAccessMeta> accesses) {
        return accesses.stream()
                .map(access -> access.method().getDeclaringClass().getName()
                        + "|" + access.method().getName()
                        + Arrays.toString(access.method().getParameterTypes())
                        + "|return=" + access.method().getReturnType().getName()
                        + "|invokable=" + access.invokable())
                .toList();
    }

    /** 构造器清单的稳定比较键：声明类、参数类型与可创建标识。 */
    private static List<String> constructorSignatures(List<ConstructorAccessMeta> accesses) {
        return accesses.stream()
                .map(access -> access.constructor().getDeclaringClass().getName()
                        + Arrays.toString(access.constructor().getParameterTypes())
                        + "|invokable=" + access.invokable())
                .toList();
    }

    /** 提取字段名集合，用于核对准入结论。 */
    private static Set<String> fieldNames(List<FieldAccessMeta> accesses) {
        Set<String> names = new HashSet<>();
        accesses.forEach(access -> names.add(access.field().getName()));
        return names;
    }

    /**
     * FT-011：同一目标类连续两次解析，三个入口的成员序列与顺序完全相同。
     */
    @Test
    void ft011CachedResultsKeepContentAndOrder() {
        for (Class<?> targetClass : new Class<?>[]{ResolverChildEntity.class, ResolverDeepChildEntity.class}) {
            String name = targetClass.getName();

            List<String> firstFields = fieldSignatures(ByteBeanMemberResolver.resolveFields(targetClass));
            List<String> secondFields = fieldSignatures(ByteBeanMemberResolver.resolveFields(targetClass));
            assertEquals(firstFields, secondFields, name + " 字段清单两次不一致");

            List<String> firstMethods = methodSignatures(ByteBeanMemberResolver.resolveMethods(targetClass));
            List<String> secondMethods = methodSignatures(ByteBeanMemberResolver.resolveMethods(targetClass));
            assertEquals(firstMethods, secondMethods, name + " 方法清单两次不一致");

            List<String> firstConstructors = constructorSignatures(
                    ByteBeanMemberResolver.resolveConstructors(targetClass));
            List<String> secondConstructors = constructorSignatures(
                    ByteBeanMemberResolver.resolveConstructors(targetClass));
            assertEquals(firstConstructors, secondConstructors, name + " 构造器清单两次不一致");
        }
    }

    /**
     * FT-012：交错解析其他目标类后，已解析目标类的三份清单仍与首轮完全一致。
     */
    @Test
    void ft012RebuiltEntriesStayConsistent() {
        List<String> childFields = fieldSignatures(ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class));
        List<String> childMethods = methodSignatures(ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class));
        List<String> childConstructors = constructorSignatures(
                ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class));

        for (int round = 0; round < 3; round++) {
            ByteBeanMemberResolver.resolveFields(ResolverDeepChildEntity.class);
            ByteBeanMemberResolver.resolveMethods(ResolverDeepChildEntity.class);
            ByteBeanMemberResolver.resolveConstructors(ResolverDeepChildEntity.class);

            assertEquals(childFields,
                    fieldSignatures(ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class)),
                    "第 " + round + " 轮字段清单变化");
            assertEquals(childMethods,
                    methodSignatures(ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class)),
                    "第 " + round + " 轮方法清单变化");
            assertEquals(childConstructors,
                    constructorSignatures(ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class)),
                    "第 " + round + " 轮构造器清单变化");
        }
    }

    /**
     * FT-013：三个入口的解析结果按域隔离，解析其它域不改变已取得的清单。
     */
    @Test
    void ft013EntriesAreIsolatedPerDomain() {
        List<String> methods = methodSignatures(ByteBeanMemberResolver.resolveMethods(ResolverDeepChildEntity.class));
        List<String> fields = fieldSignatures(ByteBeanMemberResolver.resolveFields(ResolverDeepChildEntity.class));
        List<String> constructors = constructorSignatures(
                ByteBeanMemberResolver.resolveConstructors(ResolverDeepChildEntity.class));

        assertEquals(methods,
                methodSignatures(ByteBeanMemberResolver.resolveMethods(ResolverDeepChildEntity.class)));
        assertEquals(fields, fieldSignatures(ByteBeanMemberResolver.resolveFields(ResolverDeepChildEntity.class)));
        assertEquals(constructors,
                constructorSignatures(ByteBeanMemberResolver.resolveConstructors(ResolverDeepChildEntity.class)));
        assertFalse(fields.isEmpty());
        assertFalse(methods.isEmpty());
        assertFalse(constructors.isEmpty());
    }

    /**
     * FT-014：同一可写段内按字段类型段位排序，声明顺序不参与。
     */
    @Test
    void ft014FieldTypeRankOrderOverridesDeclarationOrder() {
        List<String> names = ByteBeanMemberResolver.resolveFields(FieldTypeRankEntity.class).stream()
                .map(access -> access.field().getName())
                .toList();

        assertEquals(List.of(
                "byteField",
                "shortField",
                "intField",
                "longField",
                "floatField",
                "doubleField",
                "booleanField",
                "charField",
                "refField"
        ), names);
    }

    /**
     * FT-015：排序键优先级——声明类层级先于可写性，且 final 段内部仍按类型段位排序。
     */
    @Test
    void ft015FieldOrderPrecedenceAcrossHierarchyAndFinalSegment() {
        List<String> names = ByteBeanMemberResolver.resolveFields(FieldRankChildEntity.class).stream()
                .map(access -> access.field().getName())
                .toList();

        assertEquals(List.of(
                "childInt",
                "finalInt",
                "finalRef",
                "parentInt",
                "parentRef"
        ), names);
    }
}
