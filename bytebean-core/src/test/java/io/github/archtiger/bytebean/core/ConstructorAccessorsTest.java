package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorChildEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOuterEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOverThresholdEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVarargsEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import io.github.archtiger.bytebean.core.fixtures.constructor.TestConstructorEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverAbstractEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverEnumFixture;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.support.model.Holder;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ConstructorAccessors} 完整功能测试（FT-001 ~ FT-016）。
 * <p>
 * 用例依据 {@code docs/core/测试用例/ConstructorAccessors测试用例.md}，逐条验证聚合层的
 * 工厂、缓存、索引查询、实例化、两条路径等价性与类级硬约束。
 * 边界用例见 {@link ConstructorAccessorsBoundaryTest}。
 */
class ConstructorAccessorsTest {

    /**
     * 目标类索引空间为空时按查询落空口径返回 -1，避免从空 Holder 取访问器。
     */
    private static int constructorIndexOf(Class<?> targetClass, Class<?>... paramTypes) {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(targetClass);
        if (holder.isEmpty()) {
            return -1;
        }
        return Objects.requireNonNull(holder.value()).getConstructorIndexByParamTypes(paramTypes);
    }

    /**
     * FT-001：of() 对含可访问构造器的类返回非空 Holder。
     */
    @Test
    void ft001_ofReturnsNonEmptyHolderForEntityWithConstructors() {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(TestConstructorEntity.class);
        assertFalse(holder.isEmpty(), "含可访问构造器的类应返回非空 Holder");
        assertNotNull(holder.value());
    }

    /**
     * FT-002：of() 按目标类缓存，多次取得后索引与实例化结果一致。
     */
    @Test
    void ft002_ofCachesByTargetClass() {
        Holder<ConstructorAccessors> first = ConstructorAccessors.of(TestConstructorEntity.class);
        Holder<ConstructorAccessors> second = ConstructorAccessors.of(TestConstructorEntity.class);
        assertFalse(first.isEmpty());
        assertFalse(second.isEmpty());

        ConstructorAccessors firstAccessors = Objects.requireNonNull(first.value());
        ConstructorAccessors secondAccessors = Objects.requireNonNull(second.value());
        int index = firstAccessors.getConstructorIndexByParamTypes(int.class);
        assertEquals(index, secondAccessors.getConstructorIndexByParamTypes(int.class));
        assertEquals(42, ((TestConstructorEntity) secondAccessors.newInstance(index, 42)).getIntValue());
        assertEquals(42, ((TestConstructorEntity) firstAccessors.newInstance(index, 42)).getIntValue());
    }

    /**
     * FT-003：getConstructorIndexByParamTypes(Class...) 按参数类型精确匹配，索引可用于实例化。
     */
    @Test
    void ft003_getConstructorIndexByParamTypesMatches() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());
        int index = accessors.getConstructorIndexByParamTypes(int.class);
        assertTrue(index >= 0);
        assertEquals(42, ((TestConstructorEntity) accessors.newInstance(index, 42)).getIntValue());
    }

    /**
     * FT-004：getConstructorIndexByConstructor(Constructor) 与按参数类型查询命中同一索引。
     */
    @Test
    void ft004_getConstructorIndexByReflectConstructorMatchesParamTypeQuery() throws Exception {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());
        java.lang.reflect.Constructor<?> ctor = TestConstructorEntity.class.getDeclaredConstructor(int.class);

        int byCtor = accessors.getConstructorIndexByConstructor(ctor);
        assertTrue(byCtor >= 0);
        assertEquals(accessors.getConstructorIndexByParamTypes(int.class), byCtor);
    }

    /**
     * FT-005：单参、多参、无参构造器经统一索引与无参入口实例化后字段正确。
     */
    @Test
    void ft005_instantiateViaUnifiedIndex() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());

        TestConstructorEntity noArg = (TestConstructorEntity) accessors.newInstance();
        assertEquals(0, noArg.getIntValue());

        TestConstructorEntity byInt = (TestConstructorEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(int.class), 99);
        assertEquals(99, byInt.getIntValue());

        TestConstructorEntity byTwo = (TestConstructorEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(int.class, long.class), 1, 2L);
        assertEquals(1, byTwo.getIntValue());
        assertEquals(2L, byTwo.getLongValue());

        TestConstructorEntity byString = (TestConstructorEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(String.class), "hello");
        assertEquals("hello", byString.getStringValue());
    }

    /**
     * FT-006：常规规模构造器集合可正常实例化。
     */
    @Test
    void ft006_commonScaleConstructorsInstantiateCorrectly() {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(TestConstructorEntity.class);
        assertFalse(holder.isEmpty());

        ConstructorAccessors accessors = Objects.requireNonNull(holder.value());
        TestConstructorEntity byInt = (TestConstructorEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(int.class), 7);
        assertEquals(7, byInt.getIntValue());
        TestConstructorEntity byTwo = (TestConstructorEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(int.class, long.class), 8, 9L);
        assertEquals(8, byTwo.getIntValue());
        assertEquals(9L, byTwo.getLongValue());
    }

    /**
     * FT-007：超过阈值背景规模的构造器集合仍可正常实例化。
     */
    @Test
    void ft007_overThresholdConstructorsInstantiateCorrectly() {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(ConstructorOverThresholdEntity.class);
        assertFalse(holder.isEmpty());

        ConstructorAccessors accessors = Objects.requireNonNull(holder.value());
        ConstructorOverThresholdEntity instance = (ConstructorOverThresholdEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(int.class), 42);
        assertEquals(42, instance.getValue());
    }

    /**
     * FT-008：两条实现路径实例化同一批构造器，实例字段一致。
     */
    @Test
    void ft008_bothPathsProduceEquivalentInstances() {
        Class<?> targetClass = TestConstructorEntity.class;
        ConstructorByteCodeInvoker byteCodeInvoker = ConstructorByteCodeInvoker.of(targetClass);
        ConstructorHandleInvoker handleInvoker = ConstructorHandleInvoker.of(targetClass);
        ConstructorAccessors accessors = Objects.requireNonNull(ConstructorAccessors.of(targetClass).value());
        assertNotNull(byteCodeInvoker);
        assertNotNull(handleInvoker);

        int intIndex = accessors.getConstructorIndexByParamTypes(int.class);
        TestConstructorEntity byByteCode = (TestConstructorEntity) byteCodeInvoker.newInstance(intIndex, 42);
        TestConstructorEntity byHandle = (TestConstructorEntity) handleInvoker.newInstance(intIndex, 42);
        assertEquals(42, byByteCode.getIntValue());
        assertEquals(byByteCode.getIntValue(), byHandle.getIntValue());

        int twoIndex = accessors.getConstructorIndexByParamTypes(int.class, long.class);
        TestConstructorEntity byteCodeTwo = (TestConstructorEntity) byteCodeInvoker.newInstance(twoIndex, 1, 2L);
        TestConstructorEntity handleTwo = (TestConstructorEntity) handleInvoker.newInstance(twoIndex, 1, 2L);
        assertEquals(byteCodeTwo.getIntValue(), handleTwo.getIntValue());
        assertEquals(byteCodeTwo.getLongValue(), handleTwo.getLongValue());

        int stringIndex = accessors.getConstructorIndexByParamTypes(String.class);
        TestConstructorEntity byteCodeString = (TestConstructorEntity) byteCodeInvoker.newInstance(stringIndex, "abc");
        TestConstructorEntity handleString = (TestConstructorEntity) handleInvoker.newInstance(stringIndex, "abc");
        assertEquals(byteCodeString.getStringValue(), handleString.getStringValue());

        int eightIndex = accessors.getConstructorIndexByParamTypes(byte.class, short.class, int.class, long.class,
                float.class, double.class, boolean.class, char.class);
        Object[] args = {(byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A'};
        TestConstructorEntity byteCodeEight = (TestConstructorEntity) byteCodeInvoker.newInstance(eightIndex, args);
        TestConstructorEntity handleEight = (TestConstructorEntity) handleInvoker.newInstance(eightIndex, args);
        assertEquals(byteCodeEight.getByteValue(), handleEight.getByteValue());
        assertEquals(byteCodeEight.getCharValue(), handleEight.getCharValue());
    }

    /**
     * FT-009：abstract 类在取得访问器阶段被拒绝。
     */
    @Test
    void ft009_abstractClassRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverAbstractEntity.class));
    }

    /**
     * FT-010：enum 类在取得访问器阶段被拒绝。
     */
    @Test
    void ft010_enumClassRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverEnumFixture.class));
    }

    /**
     * FT-011：当前类 public / protected / 包私有 / private 构造器均可查询并实例化。
     */
    @Test
    void ft011_allVisibilityConstructorsAreIndexableAndCreatable() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(ConstructorVisibilityEntity.class).value());

        ConstructorVisibilityEntity byPublic = (ConstructorVisibilityEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(int.class), 11);
        assertEquals("public", byPublic.getVisibilityMarker());
        assertEquals(11, byPublic.getMarkerValue());

        ConstructorVisibilityEntity byProtected = (ConstructorVisibilityEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(long.class), 22L);
        assertEquals("protected", byProtected.getVisibilityMarker());
        assertEquals(22L, byProtected.getMarkerValue());

        ConstructorVisibilityEntity byPackagePrivate = (ConstructorVisibilityEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(String.class), "default");
        assertEquals("default", byPackagePrivate.getVisibilityMarker());
        assertEquals("default", byPackagePrivate.getMarkerValue());

        ConstructorVisibilityEntity byPrivate = (ConstructorVisibilityEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(boolean.class), true);
        assertEquals("private", byPrivate.getVisibilityMarker());
        assertEquals(true, byPrivate.getMarkerValue());
    }

    /**
     * FT-012：可变参数构造器按数组类型整体匹配，展开后的多个类型查询落空。
     */
    @Test
    void ft012_varargsConstructorMatchesWholeArrayType() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(ConstructorVarargsEntity.class).value());

        int index = accessors.getConstructorIndexByParamTypes(String[].class);
        assertTrue(index >= 0);
        ConstructorVarargsEntity entity = (ConstructorVarargsEntity) accessors.newInstance(index,
                (Object) new String[]{"a", "b"});
        assertArrayEquals(new String[]{"a", "b"}, entity.getValues());
        assertEquals(-1, accessors.getConstructorIndexByParamTypes(String.class, String.class));
    }

    /**
     * FT-013：基础类型与包装类型参数在实例化时自动拆装箱。
     */
    @Test
    void ft013_boxedAndPrimitiveArgumentsConvertAutomatically() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());

        TestConstructorEntity fromWrapper = (TestConstructorEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(int.class), Integer.valueOf(42));
        assertEquals(42, fromWrapper.getIntValue());

        TestConstructorEntity fromPrimitive = (TestConstructorEntity) accessors.newInstance(
                accessors.getConstructorIndexByParamTypes(Integer.class), 7);
        assertEquals(Integer.valueOf(7), fromPrimitive.getIntegerValue());
    }

    /**
     * FT-014：非静态内部类构造器全部被排除，聚合层返回空 Holder，查询返回 -1。
     */
    @Test
    void ft014_compilerGeneratedConstructorNotIndexed() {
        Class<?> innerClass = ConstructorOuterEntity.ConstructorInnerEntity.class;
        assertTrue(ConstructorAccessors.of(innerClass).isEmpty(),
                "内部类构造器全部被排除时应返回空 Holder");
        assertEquals(-1, constructorIndexOf(innerClass, ConstructorOuterEntity.class, int.class),
                "synthetic 构造器不进入索引，查询返回 -1");
    }

    /**
     * FT-015：父类构造器不进入子类清单，同参数列表命中子类自身构造器。
     */
    @Test
    void ft015_parentConstructorsAreNotIndexed() {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(ConstructorChildEntity.class).value());

        assertEquals(-1, accessors.getConstructorIndexByParamTypes(int.class));
        assertEquals(-1, accessors.getConstructorIndexByParamTypes(long.class));
        assertEquals(-1, accessors.getConstructorIndexByParamTypes(boolean.class));

        int childIndex = accessors.getConstructorIndexByParamTypes(String.class);
        assertTrue(childIndex >= 0, "子类自身构造器应进入索引");
        assertEquals("child", ((ConstructorChildEntity) accessors.newInstance(childIndex, "child")).getChildMarker());
    }

    /**
     * FT-016：按反射构造器对象精确匹配，声明类不同则落空。
     */
    @Test
    void ft016_getConstructorIndexByReflectConstructorMatchesExactly() throws Exception {
        ConstructorAccessors accessors = Objects.requireNonNull(
                ConstructorAccessors.of(TestConstructorEntity.class).value());
        java.lang.reflect.Constructor<?> own = TestConstructorEntity.class.getDeclaredConstructor(int.class);
        java.lang.reflect.Constructor<?> foreign =
                ConstructorVisibilityEntity.class.getDeclaredConstructor(int.class);
        int byType = accessors.getConstructorIndexByParamTypes(int.class);
        assertTrue(byType >= 0);
        assertEquals(byType, accessors.getConstructorIndexByConstructor(own));
        assertEquals(-1, accessors.getConstructorIndexByConstructor(foreign));
    }
}
