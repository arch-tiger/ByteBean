package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorAllTypesEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorChildEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorNoArgNotFirstEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOuterEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOverThresholdEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVarargsEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverAbstractEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverEnumFixture;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverTargetInterfaceFixture;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.RawConstructorInvoker;
import io.github.archtiger.bytebean.core.support.model.Holder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ConstructorAccessors} 完整功能测试（FT-001 ~ FT-020）。
 * <p>
 * 依据 {@code docs/core/测试用例/ConstructorAccessors测试用例.md}；同时承载
 * {@code ConstructorInvoker测试用例.md} 中属聚合层职责的 FT-017 / FT-018、FT-025 ~ FT-028。
 * FT-018 是为落实「同类内按声明顺序」新增的顺延编号。
 */
class ConstructorAccessorsTest {

    private static ConstructorAccessors accessorsOf(Class<?> targetClass) {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(targetClass);
        assertFalse(holder.isEmpty(), targetClass.getSimpleName() + " 应返回非空 Holder");
        return Objects.requireNonNull(holder.value());
    }

    /**
     * FT-001：of() 对含可访问构造器的类返回非空 Holder。
     */
    @Test
    void ft001_ofReturnsNonEmptyHolder() {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(ConstructorAllTypesEntity.class);
        assertFalse(holder.isEmpty());
        assertNotNull(holder.value());
    }

    /**
     * FT-002 / ConstructorInvoker FT-025：重复 of() 返回语义一致的访问器，不承诺同一实例。
     */
    @Test
    void ft002_repeatedOfKeepsSemantics() {
        ConstructorAccessors first = accessorsOf(ConstructorAllTypesEntity.class);
        ConstructorAccessors second = accessorsOf(ConstructorAllTypesEntity.class);
        int index = first.indexOfParams(int.class);
        assertEquals(index, second.indexOfParams(int.class));
        assertEquals(42, ((ConstructorAllTypesEntity) first.newInstance(index, 42)).getIntValue());
        assertEquals(42, ((ConstructorAllTypesEntity) second.newInstance(index, 42)).getIntValue());
    }

    /**
     * FT-003：按参数类型查询索引后实例化，字段为传入值。
     */
    @Test
    void ft003_indexOfParamsAndInstantiate() {
        ConstructorAccessors accessors = accessorsOf(ConstructorAllTypesEntity.class);
        int index = accessors.indexOfParams(int.class);
        assertTrue(index >= 0);
        assertEquals(42, ((ConstructorAllTypesEntity) accessors.newInstance(index, 42)).getIntValue());
    }

    /**
     * FT-004：按反射构造器对象查询与按参数类型查询命中同一索引。
     */
    @Test
    void ft004_indexOfConstructorMatchesParamTypeQuery() throws Exception {
        ConstructorAccessors accessors = accessorsOf(ConstructorAllTypesEntity.class);
        int byCtor = accessors.indexOfConstructor(
                ConstructorAllTypesEntity.class.getDeclaredConstructor(int.class));
        assertTrue(byCtor >= 0);
        assertEquals(accessors.indexOfParams(int.class), byCtor);
    }

    /**
     * FT-005：单参 / 多参 / 无参入口实例化字段正确，无参构造器多传参数被忽略。
     */
    @Test
    void ft005_instantiateViaUnifiedIndexAndNoArgEntry() {
        ConstructorAccessors accessors = accessorsOf(ConstructorAllTypesEntity.class);

        ConstructorAllTypesEntity noArg = (ConstructorAllTypesEntity) accessors.newInstance();
        ConstructorAllTypesEntity extraArgs = (ConstructorAllTypesEntity) accessors.newInstance(0, "ignored", 123);
        assertEquals(0, noArg.getIntValue());
        assertEquals(0, extraArgs.getIntValue());
        assertNull(extraArgs.getStringValue());

        assertEquals(99, ((ConstructorAllTypesEntity) accessors.newInstance(
                accessors.indexOfParams(int.class), 99)).getIntValue());
        ConstructorAllTypesEntity two = (ConstructorAllTypesEntity) accessors.newInstance(
                accessors.indexOfParams(int.class, long.class), 1, 2L);
        assertEquals(1, two.getIntValue());
        assertEquals(2L, two.getLongValue());
        assertEquals("hello", ((ConstructorAllTypesEntity) accessors.newInstance(
                accessors.indexOfParams(String.class), "hello")).getStringValue());
    }

    /**
     * FT-006 / ConstructorInvoker FT-027：常规规模下实例化成功，回退不改变对外 API。
     */
    @Test
    void ft006_commonScaleInstantiationKeepsApi() {
        ConstructorAccessors accessors = accessorsOf(ConstructorAllTypesEntity.class);
        RawConstructorInvoker handleInvoker = ConstructorHandleInvoker.of(ConstructorAllTypesEntity.class);
        assertNotNull(handleInvoker);

        int index = accessors.indexOfParams(int.class, long.class);
        ConstructorAllTypesEntity viaAccessors = (ConstructorAllTypesEntity) accessors.newInstance(index, 7, 8L);
        ConstructorAllTypesEntity viaHandle = (ConstructorAllTypesEntity) handleInvoker.newInstance(index, 7, 8L);
        assertEquals(7, viaAccessors.getIntValue());
        assertEquals(viaHandle.getIntValue(), viaAccessors.getIntValue());
        assertEquals(viaHandle.getLongValue(), viaAccessors.getLongValue());
    }

    /**
     * FT-007 / ConstructorInvoker FT-028：超阈值规模不改变索引空间与调用语义。
     */
    @Test
    void ft007_overThresholdInstantiationKeepsSemantics() {
        ConstructorAccessors accessors = accessorsOf(ConstructorOverThresholdEntity.class);
        int intIndex = accessors.indexOfParams(int.class);
        int stringIndex = accessors.indexOfParams(String.class);
        assertTrue(intIndex >= 0 && stringIndex >= 0);

        ConstructorOverThresholdEntity byInt = (ConstructorOverThresholdEntity) accessors.newInstance(intIndex, 42);
        assertEquals(0, byInt.getTypeOrdinal());
        assertEquals(42, byInt.getValue());
        assertEquals(8, ((ConstructorOverThresholdEntity)
                accessors.newInstance(stringIndex, "x")).getTypeOrdinal());
    }

    /**
     * FT-008 / ConstructorInvoker FT-026：两条实现路径对同一批构造器产出一致的字段值。
     */
    @Test
    void ft008_bothPathsProduceEquivalentInstances() {
        Class<?> target = ConstructorAllTypesEntity.class;
        ConstructorAccessors accessors = accessorsOf(target);
        ConstructorByteCodeInvoker byteCodeInvoker = ConstructorByteCodeInvoker.of(target);
        ConstructorHandleInvoker handleInvoker = ConstructorHandleInvoker.of(target);
        assertNotNull(byteCodeInvoker);
        assertNotNull(handleInvoker);

        int intIndex = accessors.indexOfParams(int.class);
        ConstructorAllTypesEntity byByteCode = (ConstructorAllTypesEntity) byteCodeInvoker.newInstance(intIndex, 42);
        ConstructorAllTypesEntity byHandle = (ConstructorAllTypesEntity) handleInvoker.newInstance(intIndex, 42);
        assertEquals(42, byByteCode.getIntValue());
        assertEquals(byByteCode.getIntValue(), byHandle.getIntValue());

        int twoIndex = accessors.indexOfParams(int.class, long.class);
        ConstructorAllTypesEntity byteCodeTwo = (ConstructorAllTypesEntity) byteCodeInvoker.newInstance(twoIndex, 1, 2L);
        ConstructorAllTypesEntity handleTwo = (ConstructorAllTypesEntity) handleInvoker.newInstance(twoIndex, 1, 2L);
        assertEquals(byteCodeTwo.getIntValue(), handleTwo.getIntValue());
        assertEquals(byteCodeTwo.getLongValue(), handleTwo.getLongValue());

        int stringIndex = accessors.indexOfParams(String.class);
        assertEquals(((ConstructorAllTypesEntity) byteCodeInvoker.newInstance(stringIndex, "abc")).getStringValue(),
                ((ConstructorAllTypesEntity) handleInvoker.newInstance(stringIndex, "abc")).getStringValue());

        int eightIndex = accessors.indexOfParams(byte.class, short.class, int.class, long.class,
                float.class, double.class, boolean.class, char.class);
        Object[] args = {(byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A'};
        ConstructorAllTypesEntity byteCodeEight = (ConstructorAllTypesEntity) byteCodeInvoker.newInstance(eightIndex, args);
        ConstructorAllTypesEntity handleEight = (ConstructorAllTypesEntity) handleInvoker.newInstance(eightIndex, args);
        assertEquals(byteCodeEight.getByteValue(), handleEight.getByteValue());
        assertEquals(byteCodeEight.getCharValue(), handleEight.getCharValue());
    }

    /**
     * FT-009 / ConstructorInvoker FT-017：abstract 类在 of() 阶段被拒绝，消息给出抽象类措辞。
     */
    @Test
    void ft009_abstractClassRejectedAtOf() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverAbstractEntity.class));
        assertTrue(error.getMessage().contains("abstract class has no usable constructor"));
    }

    /**
     * FT-010 / ConstructorInvoker FT-018：enum 类在 of() 阶段被拒绝，消息给出枚举措辞。
     */
    @Test
    void ft010_enumClassRejectedAtOf() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverEnumFixture.class));
        assertTrue(error.getMessage().contains("enum instantiation is forbidden by JVM"));
    }

    /**
     * FT-020：接口在 of() 阶段被拒绝，消息给出接口措辞，不复用抽象类措辞。
     */
    @Test
    void ft020_interfaceRejectedAtOfWithInterfaceMessage() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverTargetInterfaceFixture.class));
        assertTrue(error.getMessage().contains("interface has no usable constructor"));
        assertFalse(error.getMessage().contains("abstract class"));
    }

    /**
     * FT-011：四种可见性构造器均可查询并创建。
     */
    @Test
    void ft011_allVisibilityConstructorsIndexableAndCreatable() {
        ConstructorAccessors accessors = accessorsOf(ConstructorVisibilityEntity.class);

        assertEquals("public", ((ConstructorVisibilityEntity) accessors.newInstance(
                accessors.indexOfParams(int.class), 11)).getVisibilityMarker());
        assertEquals("protected", ((ConstructorVisibilityEntity) accessors.newInstance(
                accessors.indexOfParams(long.class), 22L)).getVisibilityMarker());
        assertEquals("default", ((ConstructorVisibilityEntity) accessors.newInstance(
                accessors.indexOfParams(String.class), "default")).getVisibilityMarker());
        assertEquals("private", ((ConstructorVisibilityEntity) accessors.newInstance(
                accessors.indexOfParams(boolean.class), true)).getVisibilityMarker());
    }

    /**
     * FT-012：varargs 按数组类型整体匹配，展开查询返回 -1，数组内容完整传入。
     */
    @Test
    void ft012_varargsMatchesWholeArrayType() {
        ConstructorAccessors accessors = accessorsOf(ConstructorVarargsEntity.class);
        int index = accessors.indexOfParams(String[].class);
        assertTrue(index >= 0);
        assertEquals(-1, accessors.indexOfParams(String.class, String.class));

        ConstructorVarargsEntity entity = (ConstructorVarargsEntity) accessors.newInstance(index,
                (Object) new String[]{"a", "b"});
        assertArrayEquals(new String[]{"a", "b"}, entity.getValues());
    }

    /**
     * FT-013：基本参数传包装值、包装参数传基本值均可实例化。
     */
    @Test
    void ft013_boxedAndPrimitiveArgumentsConvertAutomatically() {
        ConstructorAccessors accessors = accessorsOf(ConstructorAllTypesEntity.class);
        assertEquals(42, ((ConstructorAllTypesEntity) accessors.newInstance(
                accessors.indexOfParams(int.class), Integer.valueOf(42))).getIntValue());
        assertEquals(Integer.valueOf(7), ((ConstructorAllTypesEntity) accessors.newInstance(
                accessors.indexOfParams(Integer.class), 7)).getIntegerValue());
    }

    /**
     * FT-014 / ConstructorInvoker FT-012：非静态内部类构造器多传外部实例可创建，两路径一致。
     */
    @Test
    void ft014_nonStaticInnerClassConstructorCreatable() {
        Class<?> innerClass = ConstructorOuterEntity.ConstructorInnerEntity.class;
        ConstructorAccessors accessors = accessorsOf(innerClass);
        int index = accessors.indexOfParams(ConstructorOuterEntity.class, int.class);
        assertTrue(index >= 0);

        Object outer = new ConstructorOuterEntity(1);
        RawConstructorInvoker byteCodeInvoker = ConstructorByteCodeInvoker.of(innerClass);
        RawConstructorInvoker handleInvoker = ConstructorHandleInvoker.of(innerClass);
        assertNotNull(byteCodeInvoker);
        assertNotNull(handleInvoker);

        ConstructorOuterEntity.ConstructorInnerEntity byAccessors =
                (ConstructorOuterEntity.ConstructorInnerEntity) accessors.newInstance(index, outer, 7);
        ConstructorOuterEntity.ConstructorInnerEntity byByteCode =
                (ConstructorOuterEntity.ConstructorInnerEntity) byteCodeInvoker.newInstance(index, outer, 7);
        ConstructorOuterEntity.ConstructorInnerEntity byHandle =
                (ConstructorOuterEntity.ConstructorInnerEntity) handleInvoker.newInstance(index, outer, 7);
        assertEquals(7, byAccessors.getInnerValue());
        assertEquals(7, byByteCode.getInnerValue());
        assertEquals(7, byHandle.getInnerValue());
    }

    /**
     * FT-015 / ConstructorInvoker FT-016：父类构造器不进子类索引，子类自身构造器仍可索引。
     */
    @Test
    void ft015_parentConstructorsNotIndexed() {
        ConstructorAccessors accessors = accessorsOf(ConstructorChildEntity.class);
        assertEquals(-1, accessors.indexOfParams(int.class));
        assertEquals(-1, accessors.indexOfParams(long.class));
        assertEquals(-1, accessors.indexOfParams(boolean.class));
        int childIndex = accessors.indexOfParams(String.class);
        assertTrue(childIndex >= 0);
        assertEquals("child", ((ConstructorChildEntity) accessors.newInstance(childIndex, "child")).getChildMarker());
    }

    /**
     * FT-016：按反射构造器对象查询时，声明类不同落空。
     */
    @Test
    void ft016_indexOfConstructorMatchesExactly() throws Exception {
        ConstructorAccessors accessors = accessorsOf(ConstructorAllTypesEntity.class);
        int byType = accessors.indexOfParams(int.class);
        assertTrue(byType >= 0);
        assertEquals(byType, accessors.indexOfConstructor(
                ConstructorAllTypesEntity.class.getDeclaredConstructor(int.class)));
        assertEquals(-1, accessors.indexOfConstructor(
                ConstructorVisibilityEntity.class.getDeclaredConstructor(int.class)));
    }

    /**
     * FT-017 / ConstructorInvoker EB-035：模块未开放时回退或空 Holder，不向调用方泄漏访问异常。
     */
    @Test
    void ft017_unopenedModuleFallsBackOrReturnsEmptyHolder() {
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
     * FT-018：构造器索引同类内按声明顺序分配（夹具中无参构造器声明在首位）。
     */
    @Test
    void ft018_constructorsFollowDeclarationOrder() {
        Class<?> target = ConstructorAllTypesEntity.class;
        ConstructorAccessors accessors = accessorsOf(target);
        List<Class<?>[]> orderedParams = new ArrayList<>();
        orderedParams.add(new Class<?>[0]);
        orderedParams.addAll(List.of(
                new Class<?>[]{int.class}, new Class<?>[]{long.class}, new Class<?>[]{float.class},
                new Class<?>[]{double.class}, new Class<?>[]{boolean.class}, new Class<?>[]{byte.class},
                new Class<?>[]{short.class}, new Class<?>[]{char.class}, new Class<?>[]{String.class},
                new Class<?>[]{Integer.class}, new Class<?>[]{int.class, long.class},
                new Class<?>[]{int.class, String.class}, new Class<?>[]{String.class, int.class},
                new Class<?>[]{int.class, long.class, double.class},
                new Class<?>[]{byte.class, short.class, int.class, long.class},
                new Class<?>[]{float.class, double.class, boolean.class, char.class},
                new Class<?>[]{byte.class, short.class, int.class, long.class,
                        float.class, double.class, boolean.class, char.class}));

        int previous = -1;
        for (Class<?>[] paramTypes : orderedParams) {
            int index = accessors.indexOfParams(paramTypes);
            assertTrue(index >= 0, "声明的构造器应可索引：" + Arrays.toString(paramTypes));
            assertTrue(index > previous, "同类内按声明顺序递增：" + Arrays.toString(paramTypes));
            previous = index;
        }
    }

    /** FT-018：按参数个数分桶查询，同参数个数不同参数类型互不串场。 */
    @Test
    void ft018ParamBucketQueryHitsExactConstructor() {
        ConstructorAccessors accessors = accessors(ConstructorAllTypesEntity.class);

        int noArg = accessors.indexOfParams(new Class<?>[0]);
        int oneInt = accessors.indexOfParams(int.class);
        int oneLong = accessors.indexOfParams(long.class);
        int intString = accessors.indexOfParams(int.class, String.class);
        int stringInt = accessors.indexOfParams(String.class, int.class);
        int threeArg = accessors.indexOfParams(int.class, long.class, double.class);

        for (int index : new int[]{noArg, oneInt, oneLong, intString, stringInt, threeArg}) {
            assertTrue(index >= 0);
        }
        assertEquals(6, new java.util.HashSet<>(java.util.List.of(noArg, oneInt, oneLong, intString, stringInt, threeArg)).size(),
                "不同参数个数的构造器应各占一个索引");

        ConstructorAllTypesEntity fromIntString =
                (ConstructorAllTypesEntity) accessors.newInstance(intString, 7, "seven");
        ConstructorAllTypesEntity fromStringInt =
                (ConstructorAllTypesEntity) accessors.newInstance(stringInt, "eight", 8);
        assertEquals(7, fromIntString.getIntValue());
        assertEquals("seven", fromIntString.getStringValue());
        assertEquals(8, fromStringInt.getIntValue());
        assertEquals("eight", fromStringInt.getStringValue());
    }

    /** FT-019：零参查询重载与传零长数组结论一致，且与声明顺序无关。 */
    @Test
    void ft019NoArgOverloadMatchesEmptyArray() {
        ConstructorAccessors accessors = accessors(ConstructorNoArgNotFirstEntity.class);

        int byOverload = accessors.indexOfParams();
        int byEmptyArray = accessors.indexOfParams(new Class<?>[0]);

        assertEquals(byEmptyArray, byOverload);
        assertEquals(1, byOverload, "无参构造器声明在单参之后，索引应为 1 而非 0");
        ConstructorNoArgNotFirstEntity created =
                (ConstructorNoArgNotFirstEntity) accessors.newInstance(byOverload);
        assertTrue(created.noArgUsed, "按该索引应命中无参构造器");
    }

    /** 取得目标类的非空聚合访问器。 */
    private static ConstructorAccessors accessors(Class<?> targetClass) {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(targetClass);
        assertFalse(holder.isEmpty(), "目标类应可定位构造器: " + targetClass.getName());
        return Objects.requireNonNull(holder.value());
    }
}
