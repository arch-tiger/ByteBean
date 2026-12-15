package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorAllTypesEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorErrorEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorThrowingEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVarargsEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverAbstractEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverEnumFixture;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverTargetInterfaceFixture;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.RawConstructorInvoker;
import io.github.archtiger.bytebean.core.support.model.Holder;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ConstructorAccessors} 极端边界测试（EB-001 ~ EB-016）。
 * <p>
 * 同时承载 {@code ConstructorInvoker测试用例.md} 的 EB-029 ~ EB-035（属聚合层职责的查询与类级边界）。
 */
class ConstructorAccessorsBoundaryTest {

    private static ConstructorAccessors accessorsOf(Class<?> targetClass) {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(targetClass);
        assertFalse(holder.isEmpty(), targetClass.getSimpleName() + " 应返回非空 Holder");
        return Objects.requireNonNull(holder.value());
    }

    /**
     * EB-001：负数统一索引抛 IllegalArgumentException，消息含索引值。
     */
    @Test
    void eb001_negativeUnifiedIndexRejected() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> accessorsOf(ConstructorAllTypesEntity.class).newInstance(-1));
        assertTrue(e.getMessage().contains("Invalid constructor index: -1"));
    }

    /**
     * EB-002：远超构造器数量的索引抛 IllegalArgumentException。
     */
    @Test
    void eb002_tooLargeUnifiedIndexRejected() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> accessorsOf(ConstructorAllTypesEntity.class).newInstance(9999));
        assertTrue(e.getMessage().contains("Invalid constructor index: 9999"));
    }

    /**
     * EB-003 / ConstructorInvoker EB-029：参数类型数组为 null 抛 NullPointerException。
     */
    @Test
    void eb003_nullParamTypesArrayThrowsNpe() {
        assertThrows(NullPointerException.class,
                () -> accessorsOf(ConstructorAllTypesEntity.class).indexOfParams((Class<?>[]) null));
    }

    /**
     * EB-004 / ConstructorInvoker EB-031：反射构造器为 null 抛 NullPointerException。
     */
    @Test
    void eb004_nullConstructorThrowsNpe() {
        assertThrows(NullPointerException.class,
                () -> accessorsOf(ConstructorAllTypesEntity.class).indexOfConstructor((Constructor<?>) null));
    }

    /**
     * EB-005 / ConstructorInvoker EB-034：of(null) / primitive / 数组分别抛约定异常。
     */
    @Test
    void eb005_ofNullPrimitiveOrArrayThrowsException() {
        assertThrows(NullPointerException.class, () -> ConstructorAccessors.of(null));
        assertThrows(IllegalArgumentException.class, () -> ConstructorAccessors.of(int.class));
        assertThrows(IllegalArgumentException.class, () -> ConstructorAccessors.of(String[].class));
    }

    /**
     * EB-006 / ConstructorInvoker EB-032：primitive 与包装类型查询互不匹配。
     */
    @Test
    void eb006_primitiveAndWrapperTypesDoNotMatch() {
        ConstructorAccessors accessors = accessorsOf(ConstructorVisibilityEntity.class);
        assertTrue(accessors.indexOfParams(int.class) >= 0);
        assertEquals(-1, accessors.indexOfParams(Integer.class));
    }

    /**
     * EB-007 / ConstructorInvoker EB-030：空参数类型数组返回无参索引 0。
     */
    @Test
    void eb007_emptyParamTypesArrayMatchesNoArgsConstructor() {
        assertEquals(0, accessorsOf(ConstructorAllTypesEntity.class).indexOfParams(new Class<?>[0]));
    }

    /**
     * EB-008：引用类型参数不兼容时，两条路径均抛 ClassCastException（0.6.0 收敛）。
     */
    @Test
    void eb008_incompatibleReferenceArgumentRejectedOnBothPaths() {
        Class<?> target = ConstructorAllTypesEntity.class;
        int index = accessorsOf(target).indexOfParams(String.class);
        ConstructorByteCodeInvoker byteCodeInvoker = ConstructorByteCodeInvoker.of(target);
        RawConstructorInvoker handleInvoker = ConstructorHandleInvoker.of(target);
        assertNotNull(byteCodeInvoker);
        assertNotNull(handleInvoker);

        assertThrows(ClassCastException.class, () -> byteCodeInvoker.newInstance(index, 123));
        assertThrows(ClassCastException.class, () -> handleInvoker.newInstance(index, 123));
    }

    /**
     * EB-009：基本类型参数为 null 时，两条路径均抛 NullPointerException（0.6.0 收敛）。
     */
    @Test
    void eb009_nullPrimitiveArgumentRejectedOnBothPaths() {
        Class<?> target = ConstructorAllTypesEntity.class;
        int index = accessorsOf(target).indexOfParams(int.class);
        ConstructorByteCodeInvoker byteCodeInvoker = ConstructorByteCodeInvoker.of(target);
        RawConstructorInvoker handleInvoker = ConstructorHandleInvoker.of(target);
        assertNotNull(byteCodeInvoker);
        assertNotNull(handleInvoker);

        assertThrows(NullPointerException.class, () -> byteCodeInvoker.newInstance(index, new Object[]{null}));
        assertThrows(NullPointerException.class, () -> handleInvoker.newInstance(index, new Object[]{null}));
    }

    /**
     * EB-013：带参构造器传 null 实参数组时，两条路径均抛 NullPointerException（D6 已统一）。
     */
    @Test
    void eb013_nullArgsArrayForParameterizedConstructorRejectedOnBothPaths() {
        Class<?> target = ConstructorAllTypesEntity.class;
        int index = accessorsOf(target).indexOfParams(int.class);
        ConstructorByteCodeInvoker byteCodeInvoker = ConstructorByteCodeInvoker.of(target);
        RawConstructorInvoker handleInvoker = ConstructorHandleInvoker.of(target);
        assertNotNull(byteCodeInvoker);
        assertNotNull(handleInvoker);

        assertThrows(NullPointerException.class, () -> byteCodeInvoker.newInstance(index, (Object[]) null));
        assertThrows(NullPointerException.class, () -> handleInvoker.newInstance(index, (Object[]) null));
    }

    /**
     * EB-012：构造器自身抛出的运行时异常与 Error 在两条路径上原样透出，零参入口同口径。
     */
    @Test
    void eb012_constructorThrownExceptionRethrownOnBothPaths() {
        ConstructorByteCodeInvoker throwingByteCode = ConstructorByteCodeInvoker.of(ConstructorThrowingEntity.class);
        RawConstructorInvoker throwingHandle = ConstructorHandleInvoker.of(ConstructorThrowingEntity.class);
        assertNotNull(throwingByteCode);
        assertNotNull(throwingHandle);

        for (RawConstructorInvoker invoker : new RawConstructorInvoker[]{throwingByteCode, throwingHandle}) {
            int index = Objects.requireNonNull(
                    ConstructorAccessors.of(ConstructorThrowingEntity.class).value()).indexOfParams(int.class);
            assertTrue(index >= 0);

            IllegalStateException withArg = assertThrows(IllegalStateException.class,
                    () -> invoker.newInstance(index, 1));
            assertEquals(ConstructorThrowingEntity.MESSAGE, withArg.getMessage());
            assertNull(withArg.getCause());

            IllegalStateException noArg = assertThrows(IllegalStateException.class,
                    () -> invoker.newInstance());
            assertEquals(ConstructorThrowingEntity.MESSAGE, noArg.getMessage());
            assertNull(noArg.getCause());
        }

        ConstructorByteCodeInvoker errorByteCode = ConstructorByteCodeInvoker.of(ConstructorErrorEntity.class);
        RawConstructorInvoker errorHandle = ConstructorHandleInvoker.of(ConstructorErrorEntity.class);
        assertNotNull(errorByteCode);
        assertNotNull(errorHandle);

        for (RawConstructorInvoker invoker : new RawConstructorInvoker[]{errorByteCode, errorHandle}) {
            int index = Objects.requireNonNull(
                    ConstructorAccessors.of(ConstructorErrorEntity.class).value()).indexOfParams(int.class);
            assertTrue(index >= 0);

            AssertionError error = assertThrows(AssertionError.class, () -> invoker.newInstance(index, 1));
            assertEquals(ConstructorErrorEntity.MESSAGE, error.getMessage());
        }
    }

    /**
     * ConstructorInvoker EB-033：接口 / abstract / enum 类在 of() 阶段被拒绝，消息按类型给出准确措辞。
     */
    @Test
    void eb033_abstractAndEnumRejectedAtOf() {
        IllegalArgumentException abstractError = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverAbstractEntity.class));
        assertTrue(abstractError.getMessage().contains("abstract class has no usable constructor"));

        IllegalArgumentException enumError = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverEnumFixture.class));
        assertTrue(enumError.getMessage().contains("enum instantiation is forbidden by JVM"));

        IllegalArgumentException interfaceError = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverTargetInterfaceFixture.class));
        assertTrue(interfaceError.getMessage().contains("interface has no usable constructor"));
    }

    /**
     * ConstructorInvoker EB-035：模块未开放时回退或空 Holder，不泄漏访问受限异常。
     */
    @Test
    void eb035_unopenedModuleFallsBackOrReturnsEmptyHolder() {
        assertDoesNotThrow(() -> {
            Holder<ConstructorAccessors> holder = ConstructorAccessors.of(java.util.ArrayList.class);
            if (!holder.isEmpty()) {
                ConstructorAccessors accessors = Objects.requireNonNull(holder.value());
                int index = accessors.indexOfParams();
                assertTrue(index >= 0);
                assertNotNull(accessors.newInstance(index));
            }
        });
    }

    /**
     * EB-010：不存在的参数个数与参数类型组合返回 -1，不抛异常且不影响其他构造器索引。
     */
    @Test
    void eb010MissingParamCombinationReturnsMinusOne() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(ConstructorAllTypesEntity.class).value());

        int existingTwoArg = accessors.indexOfParams(int.class, long.class);
        assertTrue(existingTwoArg >= 0);

        assertEquals(-1, accessors.indexOfParams(long.class, long.class));
        assertEquals(-1, accessors.indexOfParams(int.class, int.class));
        assertEquals(-1, accessors.indexOfParams(int.class, long.class, long.class));
        assertEquals(existingTwoArg, accessors.indexOfParams(int.class, long.class));
    }

    /**
     * EB-011：零参查询重载在只有带参（含 varargs）构造器的类上返回 -1，与传零长数组一致。
     */
    @Test
    void eb011NoArgOverloadReturnsMinusOneWithoutNoArgConstructor() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(ConstructorVarargsEntity.class).value());

        assertEquals(-1, accessors.indexOfParams());
        assertEquals(accessors.indexOfParams(new Class<?>[0]), accessors.indexOfParams());
    }

    /**
     * EB-014：JDK 公开类的 public 构造器经 publicLookup 回退可用，非 public 构造器不入索引。
     */
    @Test
    void eb014JdkPublicConstructorUsable() {
        ConstructorAccessors accessors = accessorsOf(String.class);
        int noArg = accessors.indexOfParams();
        assertTrue(noArg >= 0);
        assertEquals("", accessors.newInstance(noArg));

        int stringArg = accessors.indexOfParams(String.class);
        assertTrue(stringArg >= 0);
        assertEquals("abc", accessors.newInstance(stringArg, "abc"));

        // 非 public 构造器按 public 规则排除：以反射遍历逐个核对，避免绑定具体 JDK 私有构造器签名
        for (Constructor<?> constructor : String.class.getDeclaredConstructors()) {
            if (!java.lang.reflect.Modifier.isPublic(constructor.getModifiers())) {
                assertEquals(-1, accessors.indexOfConstructor(constructor), constructor.toString());
            }
        }
    }

    /**
     * EB-015：目标类构造器全为非 public（Collections）时返回空 Holder。
     */
    @Test
    void eb015JdkClassWithoutPublicConstructorReturnsEmpty() {
        assertTrue(ConstructorAccessors.of(java.util.Collections.class).isEmpty());
    }

    /**
     * EB-016：隐藏类返回空 Holder，不抛访问异常。
     */
    @Test
    void eb016HiddenClassReturnsEmptyHolder() {
        Runnable lambda = () -> {
        };
        assertTrue(lambda.getClass().isHidden());
        assertTrue(ConstructorAccessors.of(lambda.getClass()).isEmpty());
    }

    /**
     * EB-017：abstract 类重复调用 `of()` 均抛异常，类型与消息一致但异常实例不复用。
     */
    @Test
    void eb017RepeatedUnconstructableCallThrowsFreshException() {
        IllegalArgumentException first = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverAbstractEntity.class));
        IllegalArgumentException second = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverAbstractEntity.class));

        assertNotSame(first, second);
        assertEquals(first.getMessage(), second.getMessage());
        assertTrue(second.getMessage().contains("abstract class has no usable constructor"));
    }

    /**
     * EB-018：构造器域公开接口与机制接口不互相继承，基础实现不可赋给公开接口。
     */
    @Test
    void eb018PublicAndRawInterfacesAreSeparated() {
        assertTrue(ConstructorInvoker.class.isAssignableFrom(ConstructorAccessors.class));
        assertFalse(ConstructorInvoker.class.isAssignableFrom(RawConstructorInvoker.class));
        assertFalse(ConstructorInvoker.class.isAssignableFrom(ConstructorHandleInvoker.class));
        assertFalse(ConstructorInvoker.class.isAssignableFrom(ConstructorByteCodeInvoker.class));
        assertTrue(RawConstructorInvoker.class.isAssignableFrom(ConstructorHandleInvoker.class));
        assertTrue(RawConstructorInvoker.class.isAssignableFrom(ConstructorByteCodeInvoker.class));
    }
}
