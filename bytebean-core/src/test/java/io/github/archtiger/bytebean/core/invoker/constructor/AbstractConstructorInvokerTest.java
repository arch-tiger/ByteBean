package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.ReflectUtil;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorAllTypesEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorChildEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorNoArgNotFirstEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOuterEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOverThresholdEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVarargsEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import io.github.archtiger.bytebean.core.fixtures.entity.Constructor100Entity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverPrivateConstructorOnlyEntity;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 构造器完整功能镜像测试的共用用例集合（FT-001 ~ FT-031）。
 * <p>
 * FT-017 / FT-018、FT-025 ~ FT-028 属聚合层职责，落在 {@link io.github.archtiger.bytebean.core.ConstructorAccessorsTest}。
 * FT-030 验证同类内视图顺序；FT-031 验证无参创建与索引位置无关。
 */
abstract class AbstractConstructorInvokerTest {

    private ConstructorInvoker invoker;

    @BeforeEach
    void setUp() {
        invoker = invokerFor(ConstructorAllTypesEntity.class);
        assertNotNull(invoker, "夹具 A 的基础 invoker 应构建成功");
    }

    /** 由镜像文件提供本路径的基础 invoker 构建方式。 */
    protected abstract ConstructorInvoker invokerFor(Class<?> targetClass);

    /** 基础 invoker 与聚合回退的共同调用入口：两者分属机制层与公开层，不共享接口。 */
    @FunctionalInterface
    private interface ConstructorCall {
        Object newInstance(int index, Object... args);
    }

    /** 本路径 invoker 创建失败时改走聚合层的回退路径，用于验证对外语义不变。 */
    private ConstructorCall invokerOrAggregate(Class<?> targetClass) {
        ConstructorInvoker pathInvoker = invokerFor(targetClass);
        if (pathInvoker != null) {
            return pathInvoker::newInstance;
        }
        Optional<ConstructorAccessors> holder = ConstructorAccessors.of(targetClass);
        assertFalse(holder.isEmpty(), "字节码路径失败后聚合层应回退且返回非空 Optional");
        return holder.orElseThrow()::newInstance;
    }

    private static int indexOf(Class<?> targetClass, Class<?>... paramTypes) {
        Optional<ConstructorAccessors> holder = ConstructorAccessors.of(targetClass);
        assertFalse(holder.isEmpty(), targetClass.getSimpleName() + " 应返回非空 Optional");
        return holder.orElseThrow().indexOfParams(paramTypes);
    }

    // 视图位置基准：构造器在 JDK 反射原始视图（类加载快照）中的下标，索引契约以此为序
    private static int viewIndexOf(Class<?> targetClass, Class<?>... paramTypes) {
        List<Constructor<?>> constructors = ReflectUtil.getConstructors(targetClass);
        for (int position = 0; position < constructors.size(); position++) {
            if (Arrays.equals(constructors.get(position).getParameterTypes(), paramTypes)) {
                return position;
            }
        }
        throw new AssertionError("视图内不存在该构造器: " + Arrays.toString(paramTypes));
    }

    private ConstructorAllTypesEntity newEntity(int index, Object... args) {
        Object instance = assertDoesNotThrow(() -> invoker.newInstance(index, args),
                "夹具 A 构造器实例化应成功，index=" + index);
        return (ConstructorAllTypesEntity) instance;
    }

    private static void assertDefaultValues(ConstructorAllTypesEntity entity) {
        assertEquals(0, entity.getIntValue());
        assertEquals(0L, entity.getLongValue());
        assertEquals(0.0f, entity.getFloatValue(), 0.0f);
        assertEquals(0.0, entity.getDoubleValue(), 0.0);
        assertFalse(entity.isBooleanValue());
        assertEquals((byte) 0, entity.getByteValue());
        assertEquals((short) 0, entity.getShortValue());
        assertEquals('\u0000', entity.getCharValue());
        assertNull(entity.getStringValue());
        assertNull(entity.getIntegerValue());
    }

    /**
     * FT-001：空参数类型数组查询命中无参构造器，索引等于其在原始视图中的位置。
     */
    @Test
    void ft001_noArgConstructorIndexMatchesViewPosition() {
        assertEquals(viewIndexOf(ConstructorAllTypesEntity.class),
                indexOf(ConstructorAllTypesEntity.class));
    }

    /**
     * FT-002：存在的多参构造器 {@code (int, long)} 返回有效索引。
     */
    @Test
    void ft002_existingMultiParamConstructorIsIndexable() {
        assertTrue(indexOf(ConstructorAllTypesEntity.class, int.class, long.class) >= 0);
    }

    /**
     * FT-003：参数顺序参与精确匹配，{@code (long, int)} 不命中 {@code (int, long)}。
     */
    @Test
    void ft003_parameterOrderParticipatesInExactMatch() {
        assertEquals(-1, indexOf(ConstructorAllTypesEntity.class, long.class, int.class));
    }

    /**
     * FT-004：不同参数列表各占互不相同索引，且相对顺序与原始视图一致。
     */
    @Test
    void ft004_distinctParameterListsOccupyDistinctIndices() {
        int noArg = indexOf(ConstructorAllTypesEntity.class);
        int intArg = indexOf(ConstructorAllTypesEntity.class, int.class);
        int longArg = indexOf(ConstructorAllTypesEntity.class, long.class);
        int stringArg = indexOf(ConstructorAllTypesEntity.class, String.class);
        int intLong = indexOf(ConstructorAllTypesEntity.class, int.class, long.class);
        int intString = indexOf(ConstructorAllTypesEntity.class, int.class, String.class);

        List<Integer> indices = List.of(noArg, intArg, longArg, stringArg, intLong, intString);
        for (int index : indices) {
            assertTrue(index >= 0, "各参数列表应返回有效索引，实际 " + index);
        }
        Set<Integer> distinct = new HashSet<>(indices);
        assertEquals(indices.size(), distinct.size(), "不同参数列表应占用互不相同的索引");
        assertEquals(List.of(
                viewIndexOf(ConstructorAllTypesEntity.class),
                viewIndexOf(ConstructorAllTypesEntity.class, int.class),
                viewIndexOf(ConstructorAllTypesEntity.class, long.class),
                viewIndexOf(ConstructorAllTypesEntity.class, String.class),
                viewIndexOf(ConstructorAllTypesEntity.class, int.class, long.class),
                viewIndexOf(ConstructorAllTypesEntity.class, int.class, String.class)
        ), indices);
    }

    /**
     * FT-005：查询不存在的 {@code Runnable} 参数类型返回 -1。
     */
    @Test
    void ft005_unknownParameterTypeReturnsMinusOne() {
        assertEquals(-1, indexOf(ConstructorAllTypesEntity.class, Runnable.class));
    }

    /**
     * FT-006：public 构造器可索引、可创建，标记字段为传入值。
     */
    @Test
    void ft006_publicConstructorIndexableAndCreatable() {
        int index = indexOf(ConstructorVisibilityEntity.class, int.class);
        assertTrue(index >= 0);
        ConstructorVisibilityEntity entity = (ConstructorVisibilityEntity)
                invokerFor(ConstructorVisibilityEntity.class).newInstance(index, 1);
        assertEquals("public", entity.getVisibilityMarker());
        assertEquals(1, entity.getMarkerValue());
    }

    /**
     * FT-007：protected 构造器可索引、可创建。
     */
    @Test
    void ft007_protectedConstructorIndexableAndCreatable() {
        int index = indexOf(ConstructorVisibilityEntity.class, long.class);
        assertTrue(index >= 0);
        ConstructorVisibilityEntity entity = (ConstructorVisibilityEntity)
                invokerFor(ConstructorVisibilityEntity.class).newInstance(index, 2L);
        assertEquals("protected", entity.getVisibilityMarker());
        assertEquals(2L, entity.getMarkerValue());
    }

    /**
     * FT-008：包私有构造器可索引、可创建。
     */
    @Test
    void ft008_packagePrivateConstructorIndexableAndCreatable() {
        int index = indexOf(ConstructorVisibilityEntity.class, String.class);
        assertTrue(index >= 0);
        ConstructorVisibilityEntity entity = (ConstructorVisibilityEntity)
                invokerFor(ConstructorVisibilityEntity.class).newInstance(index, "default-marker");
        assertEquals("default", entity.getVisibilityMarker());
        assertEquals("default-marker", entity.getMarkerValue());
    }

    /**
     * FT-009：private 构造器可索引、可创建（含仅 private 无参构造器的类）。
     */
    @Test
    void ft009_privateConstructorIndexableAndCreatable() {
        int index = indexOf(ConstructorVisibilityEntity.class, boolean.class);
        assertTrue(index >= 0);
        ConstructorVisibilityEntity entity = (ConstructorVisibilityEntity)
                invokerFor(ConstructorVisibilityEntity.class).newInstance(index, Boolean.TRUE);
        assertEquals("private", entity.getVisibilityMarker());
        assertEquals(Boolean.TRUE, entity.getMarkerValue());

        int privateOnlyIndex = indexOf(ResolverPrivateConstructorOnlyEntity.class);
        assertEquals(0, privateOnlyIndex);
        Object instance = invokerFor(ResolverPrivateConstructorOnlyEntity.class).newInstance(privateOnlyIndex);
        assertTrue(instance instanceof ResolverPrivateConstructorOnlyEntity);
    }

    /**
     * FT-010：varargs 构造器按 {@code String[]} 数组类型整体匹配，不展开。
     */
    @Test
    void ft010_varargsMatchedByArrayTypeAsWhole() {
        assertTrue(indexOf(ConstructorVarargsEntity.class, String[].class) >= 0);
        assertEquals(-1, indexOf(ConstructorVarargsEntity.class, String.class));
    }

    /**
     * FT-011：varargs 构造器接收按整体传入的数组，内容不丢失。
     */
    @Test
    void ft011_varargsAcceptsArrayInstance() {
        int index = indexOf(ConstructorVarargsEntity.class, String[].class);
        ConstructorInvoker varargsInvoker = invokerFor(ConstructorVarargsEntity.class);
        ConstructorVarargsEntity entity = (ConstructorVarargsEntity)
                varargsInvoker.newInstance(index, new Object[]{new String[]{"a", "b"}});
        assertEquals(2, entity.getValues().length);
        assertEquals("a", entity.getValues()[0]);
        assertEquals("b", entity.getValues()[1]);
    }

    /**
     * FT-012：非静态内部类构造器进入索引，多传外部实例后可创建，两路径结果一致。
     */
    @Test
    void ft012_nonStaticInnerClassConstructorIndexableAndCreatable() {
        Class<?> innerClass = ConstructorOuterEntity.ConstructorInnerEntity.class;
        int index = indexOf(innerClass, ConstructorOuterEntity.class, int.class);
        assertTrue(index >= 0, "内部类构造器按外部实例类型 + 声明参数类型应可索引");

        Object outer = new ConstructorOuterEntity(1);
        ConstructorInvoker innerInvoker = invokerFor(innerClass);
        assertNotNull(innerInvoker);
        Object instance = innerInvoker.newInstance(index, outer, 7);
        assertTrue(instance instanceof ConstructorOuterEntity.ConstructorInnerEntity);
        assertEquals(7, ((ConstructorOuterEntity.ConstructorInnerEntity) instance).getInnerValue());
    }

    /**
     * FT-013：夹具 A 的无参构造器索引等于其视图位置（不保证为 0）。
     */
    @Test
    void ft013_noArgsConstructorIndexMatchesViewPosition() {
        assertEquals(viewIndexOf(ConstructorAllTypesEntity.class),
                indexOf(ConstructorAllTypesEntity.class));
    }

    /**
     * FT-014：无参入口成功。多传参数：字节码路径不读 args 静默忽略；Handle 路径 asSpreader(0) 由 JDK 抛错。
     */
    @Test
    void ft014_noArgCreationIgnoresExtraArguments() {
        assertDefaultValues((ConstructorAllTypesEntity) invoker.newInstance());
        int noArgIndex = indexOf(ConstructorAllTypesEntity.class);
        if (invoker instanceof ConstructorHandleInvoker) {
            assertThrows(RuntimeException.class,
                    () -> invoker.newInstance(noArgIndex, "ignored", 123));
        } else {
            assertDefaultValues((ConstructorAllTypesEntity) invoker.newInstance(noArgIndex, "ignored", 123));
        }
    }

    /**
     * FT-015：目标类不存在无参构造器时，无参入口抛 IllegalArgumentException。
     */
    @Test
    void ft015_noArgEntryFailsWhenNoArgConstructorAbsent() {
        ConstructorInvoker varargsInvoker = invokerFor(ConstructorVarargsEntity.class);
        assertNotNull(varargsInvoker);
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, varargsInvoker::newInstance);
        assertEquals("No no-arg constructor: " + ConstructorVarargsEntity.class.getName(), exception.getMessage());
    }

    /**
     * FT-016 / ConstructorAccessors FT-015：父类构造器不在子类索引中。
     */
    @Test
    void ft016_parentConstructorsExcludedFromChildIndex() {
        assertEquals(-1, indexOf(ConstructorChildEntity.class, int.class));
        assertEquals(-1, indexOf(ConstructorChildEntity.class, long.class));
        assertEquals(-1, indexOf(ConstructorChildEntity.class, boolean.class));
        assertTrue(indexOf(ConstructorChildEntity.class, String.class) >= 0,
                "子类自身声明的 (String) 构造器应可索引");
    }

    /**
     * FT-019：基本类型参数传对应包装值可自动拆箱。
     */
    @Test
    void ft019_boxedValuesUnboxedForPrimitiveParameters() {
        assertEquals(100, newEntity(indexOf(ConstructorAllTypesEntity.class, int.class),
                Integer.valueOf(100)).getIntValue());
        assertEquals(200L, newEntity(indexOf(ConstructorAllTypesEntity.class, long.class),
                Long.valueOf(200L)).getLongValue());
        assertEquals(3.5, newEntity(indexOf(ConstructorAllTypesEntity.class, double.class),
                Double.valueOf(3.5)).getDoubleValue(), 0.0);
        assertTrue(newEntity(indexOf(ConstructorAllTypesEntity.class, boolean.class),
                Boolean.TRUE).isBooleanValue());
    }

    /**
     * FT-020：引用类型参数按值传入，{@code String} 与 {@code Integer} 字段回读一致。
     */
    @Test
    void ft020_referenceTypeParametersPassedThrough() {
        assertEquals("hello", newEntity(indexOf(ConstructorAllTypesEntity.class, String.class),
                "hello").getStringValue());
        assertEquals(Integer.valueOf(42), newEntity(indexOf(ConstructorAllTypesEntity.class, Integer.class),
                42).getIntegerValue());
    }

    /**
     * FT-021：9 个单参构造器逐一实例化，字段值与传入值一致。
     */
    @Test
    void ft021_allSingleParamConstructorsPassValues() {
        assertEquals(11, newEntity(indexOf(ConstructorAllTypesEntity.class, int.class), 11).getIntValue());
        assertEquals(12L, newEntity(indexOf(ConstructorAllTypesEntity.class, long.class), 12L).getLongValue());
        assertEquals(13.5f, newEntity(indexOf(ConstructorAllTypesEntity.class, float.class), 13.5f).getFloatValue(), 0.0f);
        assertEquals(14.5, newEntity(indexOf(ConstructorAllTypesEntity.class, double.class), 14.5).getDoubleValue(), 0.0);
        assertTrue(newEntity(indexOf(ConstructorAllTypesEntity.class, boolean.class), true).isBooleanValue());
        assertEquals((byte) 15, newEntity(indexOf(ConstructorAllTypesEntity.class, byte.class), (byte) 15).getByteValue());
        assertEquals((short) 16, newEntity(indexOf(ConstructorAllTypesEntity.class, short.class), (short) 16).getShortValue());
        assertEquals('A', newEntity(indexOf(ConstructorAllTypesEntity.class, char.class), 'A').getCharValue());
        assertEquals("str", newEntity(indexOf(ConstructorAllTypesEntity.class, String.class), "str").getStringValue());
    }

    /**
     * FT-022：3 / 4 / 8 参构造器全部字段值与传入值一致（Integer 单参覆盖 9 个单参之外）。
     */
    @Test
    void ft022_multiParamConstructorsPassAllValues() {
        ConstructorAllTypesEntity three = newEntity(
                indexOf(ConstructorAllTypesEntity.class, int.class, long.class, double.class), 1, 2L, 3.0);
        assertEquals(1, three.getIntValue());
        assertEquals(2L, three.getLongValue());
        assertEquals(3.0, three.getDoubleValue(), 0.0);

        ConstructorAllTypesEntity fourIntegral = newEntity(
                indexOf(ConstructorAllTypesEntity.class, byte.class, short.class, int.class, long.class),
                (byte) 1, (short) 2, 3, 4L);
        assertEquals((byte) 1, fourIntegral.getByteValue());
        assertEquals((short) 2, fourIntegral.getShortValue());
        assertEquals(3, fourIntegral.getIntValue());
        assertEquals(4L, fourIntegral.getLongValue());

        ConstructorAllTypesEntity fourMixed = newEntity(
                indexOf(ConstructorAllTypesEntity.class, float.class, double.class, boolean.class, char.class),
                5.0f, 6.0, true, 'X');
        assertEquals(5.0f, fourMixed.getFloatValue(), 0.0f);
        assertEquals(6.0, fourMixed.getDoubleValue(), 0.0);
        assertTrue(fourMixed.isBooleanValue());
        assertEquals('X', fourMixed.getCharValue());

        ConstructorAllTypesEntity eight = newEntity(
                indexOf(ConstructorAllTypesEntity.class, byte.class, short.class, int.class, long.class,
                        float.class, double.class, boolean.class, char.class),
                (byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A');
        assertEquals((byte) 1, eight.getByteValue());
        assertEquals((short) 2, eight.getShortValue());
        assertEquals(3, eight.getIntValue());
        assertEquals(4L, eight.getLongValue());
        assertEquals(5.0f, eight.getFloatValue(), 0.0f);
        assertEquals(6.0, eight.getDoubleValue(), 0.0);
        assertTrue(eight.isBooleanValue());
        assertEquals('A', eight.getCharValue());
    }

    /**
     * FT-023：100 参数构造器传入 1..100 后 sum 为 5050；生成失败时回退不改变结果。
     */
    @Test
    void ft023_hundredParamConstructorInstantiation() {
        Class<?>[] paramTypes = new Class<?>[100];
        Arrays.fill(paramTypes, int.class);
        Object[] args = new Object[100];
        for (int i = 0; i < 100; i++) {
            args[i] = i + 1;
        }

        int index = indexOf(Constructor100Entity.class, paramTypes);
        assertTrue(index >= 0);
        ConstructorCall hundredInvoker = invokerOrAggregate(Constructor100Entity.class);
        Constructor100Entity entity = (Constructor100Entity) hundredInvoker.newInstance(index, args);
        assertEquals(100, entity.parameterCount);
        assertEquals(5050, entity.sum);
    }

    /**
     * FT-024：构造器数量超阈值时索引与调用语义不变，回退不改变对外 API。
     */
    @Test
    void ft024_overThresholdConstructorsKeepSemantics() {
        int intIndex = indexOf(ConstructorOverThresholdEntity.class, int.class);
        int longIndex = indexOf(ConstructorOverThresholdEntity.class, long.class);
        int stringIndex = indexOf(ConstructorOverThresholdEntity.class, String.class);
        int booleanIndex = indexOf(ConstructorOverThresholdEntity.class, boolean.class);
        int listIndex = indexOf(ConstructorOverThresholdEntity.class, java.util.List.class);
        assertTrue(intIndex >= 0 && longIndex >= 0 && stringIndex >= 0
                && booleanIndex >= 0 && listIndex >= 0);

        ConstructorCall overThresholdInvoker = invokerOrAggregate(ConstructorOverThresholdEntity.class);
        assertEquals(0, ((ConstructorOverThresholdEntity) overThresholdInvoker.newInstance(intIndex, 42)).getTypeOrdinal());
        assertEquals(1, ((ConstructorOverThresholdEntity) overThresholdInvoker.newInstance(longIndex, 43L)).getTypeOrdinal());
        assertEquals(8, ((ConstructorOverThresholdEntity) overThresholdInvoker.newInstance(stringIndex, "x")).getTypeOrdinal());
        assertEquals(4, ((ConstructorOverThresholdEntity) overThresholdInvoker.newInstance(booleanIndex, true)).getTypeOrdinal());
        assertEquals(20, ((ConstructorOverThresholdEntity)
                overThresholdInvoker.newInstance(listIndex, java.util.List.of())).getTypeOrdinal());
    }

    /**
     * FT-029：同一索引反复创建、不同索引交替创建均返回独立实例，失败调用不污染后续。
     */
    @Test
    void ft029_repeatedCreationReturnsIndependentInstances() {
        int intIndex = indexOf(ConstructorAllTypesEntity.class, int.class);
        int stringIndex = indexOf(ConstructorAllTypesEntity.class, String.class);

        ConstructorAllTypesEntity first = newEntity(intIndex, 7);
        ConstructorAllTypesEntity second = newEntity(intIndex, 7);
        ConstructorAllTypesEntity third = newEntity(stringIndex, "s");
        ConstructorAllTypesEntity fourth = newEntity(intIndex, 8);

        List<ConstructorAllTypesEntity> instances = List.of(first, second, third, fourth);
        for (int i = 0; i < instances.size(); i++) {
            for (int j = i + 1; j < instances.size(); j++) {
                assertNotSame(instances.get(i), instances.get(j));
            }
        }
        assertEquals(7, first.getIntValue());
        assertEquals("s", third.getStringValue());
        assertEquals(8, fourth.getIntValue());

        // 少传参数自然抛错（AALOAD 越界），失败不污染后续创建
        assertThrows(RuntimeException.class,
                () -> invoker.newInstance(indexOf(ConstructorAllTypesEntity.class, int.class, long.class), 1));

        ConstructorAllTypesEntity afterFailure = newEntity(intIndex, 9);
        assertNotSame(first, afterFailure);
        assertEquals(9, afterFailure.getIntValue());
        assertEquals(7, first.getIntValue());
    }

    /**
     * FT-030：同类内构造器索引按原始视图顺序分配（夹具 A 的 18 个构造器逐个对照）。
     */
    @Test
    void ft030_constructorsFollowViewOrder() {
        Class<?> target = ConstructorAllTypesEntity.class;
        List<Constructor<?>> view = ReflectUtil.getConstructors(target);
        assertEquals(18, view.size());
        for (int position = 0; position < view.size(); position++) {
            Class<?>[] paramTypes = view.get(position).getParameterTypes();
            assertEquals(position, indexOf(target, paramTypes),
                    "同类内应按视图顺序递增：" + Arrays.toString(paramTypes));
        }
    }

    /**
     * FT-031：无参构造器不在视图首位时，newInstance() 仍绑定无参构造器而非索引 0。
     */
    @Test
    void ft031_noArgEntryBindsNoArgConstructorRegardlessOfPosition() {
        ConstructorInvoker noArgNotFirstInvoker = invokerFor(ConstructorNoArgNotFirstEntity.class);
        assertNotNull(noArgNotFirstInvoker);
        assertEquals(viewIndexOf(ConstructorNoArgNotFirstEntity.class),
                indexOf(ConstructorNoArgNotFirstEntity.class));
        ConstructorNoArgNotFirstEntity instance =
                (ConstructorNoArgNotFirstEntity) noArgNotFirstInvoker.newInstance();
        assertTrue(instance.noArgUsed);
    }
}
