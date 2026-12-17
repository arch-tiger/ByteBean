package io.github.archtiger.bytebean.core.internal.support.resolver;

import io.github.archtiger.bytebean.core.fixtures.loader.DetachedClassLoader;
import io.github.archtiger.bytebean.core.fixtures.loader.GeneratingClassLoader;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverAbstractEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverChildEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeclarationOrderEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverEnumFixture;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverRecordEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverTargetInterfaceFixture;
import io.github.archtiger.bytebean.core.internal.support.constant.ByteBeanConstant;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.model.MethodAccessMeta;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ByteBeanMemberResolver} 极端边界测试（EB-001 ~ EB-016）。
 * <p>
 * 依据 docs/core/测试用例/ByteBeanMemberResolver测试用例.md，验证 null、非法类型、
 * abstract/enum 硬约束、无实例成员类型、class 资源不可用与解析规模上限的拦截行为。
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
     * EB-003：abstract 类的构造器解析被类级别硬约束拒绝，消息给出抽象类措辞。
     */
    @Test
    void eb003AbstractClassConstructorIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverAbstractEntity.class));
        assertTrue(error.getMessage().contains("abstract class has no usable constructor"));
    }

    /**
     * EB-004：enum 类型的构造器解析被类级别硬约束拒绝，消息给出枚举措辞。
     */
    @Test
    void eb004EnumClassConstructorIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverEnumFixture.class));
        assertTrue(error.getMessage().contains("enum instantiation is forbidden by JVM"));
    }

    /**
     * EB-011：接口的构造器解析被拒绝，消息给出接口措辞，不复用抽象类措辞。
     */
    @Test
    void eb011InterfaceConstructorIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverTargetInterfaceFixture.class));
        assertTrue(error.getMessage().contains("interface has no usable constructor"));
        assertFalse(error.getMessage().contains("abstract class"));
    }

    /**
     * EB-012：接口、抽象类、枚举三类的拒绝消息互不相同且与目标形态对应。
     */
    @Test
    void eb012UnconstructableKindsHaveDistinctMessages() {
        String interfaceMessage = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverTargetInterfaceFixture.class)).getMessage();
        String abstractMessage = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverAbstractEntity.class)).getMessage();
        String enumMessage = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverEnumFixture.class)).getMessage();

        assertEquals(3, java.util.Set.of(interfaceMessage, abstractMessage, enumMessage).size());
        assertTrue(interfaceMessage.contains("interface"));
        assertTrue(abstractMessage.contains("abstract class"));
        assertTrue(enumMessage.contains("enum"));
    }

    /**
     * EB-005：Object 无实例字段，且其声明方法不入索引，两个入口返回空列表。
     */
    @Test
    void eb005NoInstanceMembersReturnsEmptyList() {
        assertTrue(ByteBeanMemberResolver.resolveFields(Object.class).isEmpty());
        assertTrue(ByteBeanMemberResolver.resolveMethods(Object.class).isEmpty());
    }

    /**
     * EB-006：记录类过滤 {@code java.lang.Record} 声明的方法，自身生成的覆写与访问器保留。
     */
    @Test
    void eb006RecordDeclaredMethodsAreFiltered() {
        final List<MethodAccessMeta> methods = ByteBeanMemberResolver.resolveMethods(ResolverRecordEntity.class);

        assertTrue(methods.stream().noneMatch(access -> access.method().getDeclaringClass() == Record.class),
                "java.lang.Record 声明的方法不应进入索引");
        for (String name : new String[]{"toString", "hashCode", "equals", "name", "age"}) {
            assertTrue(methods.stream().anyMatch(access ->
                            access.method().getDeclaringClass() == ResolverRecordEntity.class
                                    && access.method().getName().equals(name)),
                    name + " 应由记录类自身声明并保留");
        }
    }

    /**
     * EB-007：已成功解析过的目标类再传 null，仍每次抛 NullPointerException，且前后解析结果一致。
     */
    @Test
    void eb007NullRejectedAfterSuccessfulResolve() {
        List<String> fieldsBefore = describe(ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class));
        List<String> methodsBefore = ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class).stream()
                .map(access -> access.method().toString()).toList();
        int constructorsBefore = ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class).size();

        assertThrows(NullPointerException.class, () -> ByteBeanMemberResolver.resolveFields(null));
        assertThrows(NullPointerException.class, () -> ByteBeanMemberResolver.resolveMethods(null));
        assertThrows(NullPointerException.class, () -> ByteBeanMemberResolver.resolveConstructors(null));

        assertEquals(fieldsBefore, describe(ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class)));
        assertEquals(methodsBefore, ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class).stream()
                .map(access -> access.method().toString()).toList());
        assertEquals(constructorsBefore,
                ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class).size());
    }

    /**
     * EB-008：abstract 类的构造器解析连续失败，每次抛新异常，同类的字段 / 方法解析正常。
     */
    @Test
    void eb008AbstractConstructorFailureRepeatsConsistently() {
        IllegalArgumentException first = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverAbstractEntity.class));
        IllegalArgumentException second = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverAbstractEntity.class));
        assertNotSame(first, second);
        assertEquals(first.getMessage(), second.getMessage());
        assertNotNull(ByteBeanMemberResolver.resolveFields(ResolverAbstractEntity.class));
        assertNotNull(ByteBeanMemberResolver.resolveMethods(ResolverAbstractEntity.class));
        assertFalse(ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class).isEmpty());
    }

    /**
     * EB-009：enum 类的构造器解析连续失败，且不影响其他目标类的构造器清单。
     */
    @Test
    void eb009EnumConstructorFailureRepeatsConsistently() {
        int otherBefore = ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class).size();
        for (int round = 0; round < 2; round++) {
            assertThrows(IllegalArgumentException.class,
                    () -> ByteBeanMemberResolver.resolveConstructors(ResolverEnumFixture.class));
        }
        assertEquals(otherBefore, ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class).size());
    }

    /**
     * EB-010：三个入口返回的清单不可修改，修改抛 UnsupportedOperationException 且内容不变。
     */
    @Test
    void eb010ReturnedListsAreUnmodifiable() {
        List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(ResolverChildEntity.class);
        int sizeBefore = fields.size();
        assertThrows(UnsupportedOperationException.class, () -> fields.add(null));
        assertThrows(UnsupportedOperationException.class, () -> fields.remove(0));
        assertThrows(UnsupportedOperationException.class, fields::clear);
        assertEquals(sizeBefore, fields.size());

        assertThrows(UnsupportedOperationException.class,
                () -> ByteBeanMemberResolver.resolveMethods(ResolverChildEntity.class).clear());
        assertThrows(UnsupportedOperationException.class,
                () -> ByteBeanMemberResolver.resolveConstructors(ResolverChildEntity.class).clear());
    }

    /**
     * EB-013：读不到 class 资源时，声明顺序按名称 + 描述符确定性回退，与源码声明顺序不同。
     */
    @Test
    void eb013UnreadableClassResourceFallsBackToNameOrder() {
        assertEquals(List.of("zeta", "alpha"), fieldNames(ResolverDeclarationOrderEntity.class));

        final Class<?> detached = DetachedClassLoader.blockingResources()
                .define(ResolverDeclarationOrderEntity.class);
        assertEquals(List.of("alpha", "zeta"), fieldNames(detached),
                "class 资源不可用时按名称排序，不依赖反射视图顺序");
    }

    /**
     * EB-014：class 资源体积超过上限时同样按名称确定性回退，不读取超大资源。
     */
    @Test
    void eb014OversizedClassResourceFallsBackToNameOrder() {
        final Class<?> detached = DetachedClassLoader
                .fakeClassResource(ByteBeanConstant.MAX_CLASS_RESOURCE_BYTES + 1)
                .define(ResolverDeclarationOrderEntity.class);
        assertEquals(List.of("alpha", "zeta"), fieldNames(detached),
                "超出资源体积上限时按名称排序");
    }

    /**
     * EB-015：继承链深度超过上限时拒绝解析，消息指出超限项。
     */
    @Test
    void eb015HierarchyDepthLimitIsEnforced() {
        final Class<?> deepest = defineHierarchy(ByteBeanConstant.MAX_HIERARCHY_DEPTH + 1);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveFields(deepest));
        assertTrue(error.getMessage().contains("hierarchy depth exceeds"));
    }

    /**
     * EB-016：成员数超过上限时拒绝解析，消息指出实际成员数与上限。
     */
    @Test
    void eb016MemberCountLimitIsEnforced() {
        final Class<?> heavy = defineFieldHeavy(ByteBeanConstant.MAX_RESOLVED_MEMBERS + 1);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ByteBeanMemberResolver.resolveFields(heavy));
        assertTrue(error.getMessage().contains("member count"));
    }

    private static List<String> fieldNames(Class<?> targetClass) {
        return ByteBeanMemberResolver.resolveFields(targetClass).stream()
                .map(access -> access.field().getName())
                .toList();
    }

    // 生成 depth + 1 层继承链，每层一个 public int 字段
    private static Class<?> defineHierarchy(int depth) {
        final GeneratingClassLoader loader = new GeneratingClassLoader();
        String superName = "java/lang/Object";
        Class<?> defined = null;
        for (int i = 0; i <= depth; i++) {
            final String name = "generated/Depth" + i;
            final ClassWriter writer = new ClassWriter(0);
            writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, superName, null);
            writer.visitField(Opcodes.ACC_PUBLIC, "value", "I", null, null).visitEnd();
            writer.visitEnd();
            defined = loader.define(name.replace('/', '.'), writer.toByteArray());
            superName = name;
        }
        return Objects.requireNonNull(defined);
    }

    // 生成含 fieldCount 个 public int 字段的单个类
    private static Class<?> defineFieldHeavy(int fieldCount) {
        final ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "generated/FieldHeavy", null, "java/lang/Object", null);
        for (int i = 0; i < fieldCount; i++) {
            writer.visitField(Opcodes.ACC_PUBLIC, "f" + i, "I", null, null).visitEnd();
        }
        writer.visitEnd();
        return new GeneratingClassLoader().define("generated.FieldHeavy", writer.toByteArray());
    }

    /** 字段清单的稳定比较键，仅用于前后一致性核对。 */
    private static List<String> describe(List<FieldAccessMeta> accesses) {
        return accesses.stream()
                .map(access -> access.field().toString() + "|writable=" + access.writable())
                .toList();
    }
}
