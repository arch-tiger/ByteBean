package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorAllTypesEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorErrorEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOverThresholdEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorThrowingEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorWideParamsEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverAbstractEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverEnumFixture;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverTargetInterfaceFixture;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.RawConstructorInvoker;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ConstructorAccessors} 极端边界测试（EB-001 ~ EB-021）。
 * <p>
 * 同时承载 {@code } 的 EB-029 ~ EB-035（属聚合层职责的查询与类级边界）。
 */
class ConstructorAccessorsBoundaryTest {

    private static ConstructorAccessors accessorsOf(Class<?> targetClass) {
        Optional<ConstructorAccessors> holder = ConstructorAccessors.of(targetClass);
        assertFalse(holder.isEmpty(), targetClass.getSimpleName() + " 应返回非空 Optional");
        return holder.orElseThrow();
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
     * EB-007 / ConstructorInvoker EB-030：空参数类型数组命中无参构造器，索引等于其视图位置。
     */
    @Test
    void eb007_emptyParamTypesArrayMatchesNoArgsConstructor() {
        Class<?> target = ConstructorAllTypesEntity.class;
        ConstructorAccessors accessors = accessorsOf(target);
        List<Constructor<?>> view = ReflectUtil.getConstructors(target);
        int noArgPosition = 0;
        while (view.get(noArgPosition).getParameterCount() != 0) {
            noArgPosition++;
        }
        assertEquals(noArgPosition, accessors.indexOfParams(new Class<?>[0]));
        assertEquals(noArgPosition, accessors.indexOfConstructor(view.get(noArgPosition)));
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
            int index = 
                    ConstructorAccessors.of(ConstructorThrowingEntity.class).orElseThrow().indexOfParams(int.class);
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
            int index = 
                    ConstructorAccessors.of(ConstructorErrorEntity.class).orElseThrow().indexOfParams(int.class);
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
     * ConstructorInvoker EB-035：模块未开放时回退或空 Optional，不泄漏访问受限异常。
     */
    @Test
    void eb035_unopenedModuleFallsBackOrReturnsEmptyOptional() {
        assertDoesNotThrow(() -> {
            Optional<ConstructorAccessors> holder = ConstructorAccessors.of(java.util.ArrayList.class);
            if (!holder.isEmpty()) {
                ConstructorAccessors accessors = holder.orElseThrow();
                int index = accessors.indexOfParams(new Class<?>[0]);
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
        ConstructorAccessors accessors = 
                ConstructorAccessors.of(ConstructorAllTypesEntity.class).orElseThrow();

        int existingTwoArg = accessors.indexOfParams(int.class, long.class);
        assertTrue(existingTwoArg >= 0);

        assertEquals(-1, accessors.indexOfParams(long.class, long.class));
        assertEquals(-1, accessors.indexOfParams(int.class, int.class));
        assertEquals(-1, accessors.indexOfParams(int.class, long.class, long.class));
        assertEquals(existingTwoArg, accessors.indexOfParams(int.class, long.class));
    }

    /**
     * EB-014：JDK 公开类的 public 构造器优先经 public 模式字节码创建，失败才回退 publicLookup 句柄；非 public 构造器不入索引。
     */
    @Test
    void eb014JdkPublicConstructorUsable() {
        ConstructorAccessors accessors = accessorsOf(String.class);
        int noArg = accessors.indexOfParams(new Class<?>[0]);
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
     * EB-021：PUBLIC_ONLY 声明类优先走 public 模式字节码，构造器索引与 public 句柄视图一致。
     */
    @Test
    void eb021JdkPublicClassUsesPublicByteCodePath() throws ReflectiveOperationException {
        ConstructorByteCodeInvoker publicByteCode = ConstructorByteCodeInvoker.ofPublic(String.class);
        assertNotNull(publicByteCode, "String 的 public 构造器应留在 public 模式字节码路径");

        ConstructorAccessors accessors = accessorsOf(String.class);
        int index = accessors.indexOfParams(String.class);
        assertTrue(index >= 0);
        assertSame(publicByteCode, routedInvoker(accessors), "聚合层应路由到 public 模式字节码访问器");

        assertEquals("abc", publicByteCode.newInstance(index, "abc"));
        ConstructorHandleInvoker handleView = ConstructorHandleInvoker.tryOf(String.class, true);
        assertNotNull(handleView);
        assertEquals("abc", handleView.newInstance(index, "abc"));
        assertEquals("abc", accessors.newInstance(index, "abc"));
    }

    // 取聚合层持有的基础 invoker，用于确认 PUBLIC_ONLY 未回退句柄
    private static RawConstructorInvoker routedInvoker(ConstructorAccessors accessors)
            throws ReflectiveOperationException {
        java.lang.reflect.Field invoker = ConstructorAccessors.class.getDeclaredField("constructorInvoker");
        invoker.setAccessible(true);
        return (RawConstructorInvoker) invoker.get(accessors);
    }

    /**
     * EB-015：目标类构造器全为非 public（Collections）时返回空 Optional。
     */
    @Test
    void eb015JdkClassWithoutPublicConstructorReturnsEmpty() {
        assertTrue(ConstructorAccessors.of(java.util.Collections.class).isEmpty());
    }

    /**
     * EB-016：隐藏类返回空 Optional，不抛访问异常。
     */
    @Test
    void eb016HiddenClassReturnsEmptyOptional() {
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
        assertTrue(ConstructorInvoker.class.isSealed());
        assertEquals(List.of(ConstructorAccessors.class), List.of(ConstructorInvoker.class.getPermittedSubclasses()));
        assertFalse(ConstructorInvoker.class.isAssignableFrom(RawConstructorInvoker.class));
        assertFalse(ConstructorInvoker.class.isAssignableFrom(ConstructorHandleInvoker.class));
        assertFalse(ConstructorInvoker.class.isAssignableFrom(ConstructorByteCodeInvoker.class));
        assertTrue(RawConstructorInvoker.class.isAssignableFrom(ConstructorHandleInvoker.class));
        assertTrue(RawConstructorInvoker.class.isAssignableFrom(ConstructorByteCodeInvoker.class));
    }

    /**
     * EB-019：构造器分片后逐索引命中各自的构造器，越界索引被拒。
     */
    @Test
    void eb019_shardedConstructorsDispatchEveryIndex() {
        ConstructorByteCodeInvoker byteCodeInvoker =
                ConstructorByteCodeInvoker.of(ConstructorOverThresholdEntity.class);
        assertNotNull(byteCodeInvoker, "21 个构造器应留在字节码路径");
        ConstructorAccessors accessors = accessorsOf(ConstructorOverThresholdEntity.class);

        Class<?>[] paramTypes = {
                int.class, long.class, float.class, double.class, boolean.class, byte.class, short.class,
                char.class, String.class, Integer.class, Long.class, Float.class, Double.class,
                Boolean.class, Byte.class, Short.class, Character.class, Object.class, CharSequence.class,
                StringBuilder.class, List.class
        };
        Object[] values = {
                42, 43L, 1.5f, 2.5d, true, (byte) 6, (short) 7, 'x', "s", 1, 2L, 3f, 4d,
                true, (byte) 8, (short) 9, 'y', new Object(), new StringBuilder("q"),
                new StringBuilder("q"), List.of()
        };

        for (int i = 0; i < paramTypes.length; i++) {
            int index = accessors.indexOfParams(paramTypes[i]);
            assertTrue(index >= 0, "构造器应进入统一索引：" + paramTypes[i]);
            ConstructorOverThresholdEntity instance =
                    (ConstructorOverThresholdEntity) accessors.newInstance(index, values[i]);
            assertEquals(i, instance.getTypeOrdinal(), "索引应命中声明序号：" + paramTypes[i]);
        }

        IllegalArgumentException tooLarge = assertThrows(IllegalArgumentException.class,
                () -> byteCodeInvoker.newInstance(paramTypes.length, "x"));
        assertTrue(tooLarge.getMessage().contains("Invalid constructor index: " + paramTypes.length));
        assertThrows(IllegalArgumentException.class, () -> byteCodeInvoker.newInstance(-1));
    }

    /**
     * EB-020：高参数构造器的分片候选全部超阈值时回退单片，逐索引仍正确。
     */
    @Test
    void eb020WideParameterConstructorsFallBackToSingleTable() {
        assertNotNull(ConstructorByteCodeInvoker.of(ConstructorWideParamsEntity.class),
                "4 个 9 参构造器应留在字节码路径");
        ConstructorAccessors accessors = accessorsOf(ConstructorWideParamsEntity.class);

        ConstructorWideParamsEntity byInt = (ConstructorWideParamsEntity) accessors.newInstance(
                accessors.indexOfParams(repeat(int.class)), 1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertEquals(0, byInt.getKind());
        assertEquals(45, byInt.getTotal());

        ConstructorWideParamsEntity byLong = (ConstructorWideParamsEntity) accessors.newInstance(
                accessors.indexOfParams(repeat(long.class)), 1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L);
        assertEquals(1, byLong.getKind());
        assertEquals(45, byLong.getTotal());

        ConstructorWideParamsEntity byFloat = (ConstructorWideParamsEntity) accessors.newInstance(
                accessors.indexOfParams(repeat(float.class)), 1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f);
        assertEquals(2, byFloat.getKind());
        assertEquals(45, byFloat.getTotal());

        ConstructorWideParamsEntity byString = (ConstructorWideParamsEntity) accessors.newInstance(
                accessors.indexOfParams(repeat(String.class)), "a", "b", "c", "d", "e", "f", "g", "h", "i");
        assertEquals(3, byString.getKind());
        assertEquals(9, byString.getTotal());

        IllegalArgumentException tooLarge = assertThrows(IllegalArgumentException.class,
                () -> accessors.newInstance(4));
        assertTrue(tooLarge.getMessage().contains("Invalid constructor index: 4"));
    }

    private static Class<?>[] repeat(Class<?> type) {
        Class<?>[] types = new Class<?>[9];
        Arrays.fill(types, type);
        return types;
    }
}
