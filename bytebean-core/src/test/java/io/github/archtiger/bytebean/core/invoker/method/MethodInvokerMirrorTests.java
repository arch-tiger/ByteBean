package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.fixtures.method.BridgeEntity;
import io.github.archtiger.bytebean.core.fixtures.method.BusinessBoomError;
import io.github.archtiger.bytebean.core.fixtures.method.BusinessBoomException;
import io.github.archtiger.bytebean.core.fixtures.method.ConcreteModifierEntity;
import io.github.archtiger.bytebean.core.fixtures.method.DefaultMethodImplEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ExplodingMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ExplodingVariantsEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodParentEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ModifierMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.NoMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.OverloadEntity;
import io.github.archtiger.bytebean.core.fixtures.method.PrimitiveZeroArgChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.PrimitiveZeroArgParentEntity;
import io.github.archtiger.bytebean.core.fixtures.method.RouteChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SameSignatureChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SingleArityMethodsEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ShardedPrimitiveMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SpecialSignatureEntity;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 两条基础 RawMethodInvoker 实现路径共用的镜像用例集合（FT-001 ~ FT-061）。
 * <p>
 * 具体测试类只提供对应实现路径的 invoker 工厂；用例与预期以
 */
abstract class MethodInvokerMirrorTests {

    /** 返回指定声明类对应的基础 invoker。 */
    protected abstract RawMethodInvoker invoker(Class<?> declaringClass);

    /** 获取目标类的非空聚合访问器。 */
    protected static MethodAccessors accessors(Class<?> targetClass) {
        Optional<MethodAccessors> holder = MethodAccessors.of(targetClass);
        assertTrue(holder.isPresent(), "目标类应可定位方法: " + targetClass.getName());
        return holder.orElseThrow();
    }

    /** 查询目标类的统一索引。 */
    protected static int unifiedIndex(Class<?> targetClass, String name, Class<?>... parameterTypes) {
        return accessors(targetClass).indexOfNameAndParams(name, parameterTypes);
    }

    /** 查询声明类局部索引，索引空间与基础 invoker 同源。 */
    protected static int localIndex(Class<?> declaringClass, String name, Class<?>... parameterTypes) {
        return localMethod(declaringClass, name, parameterTypes).index();
    }

    private static MethodIdentify localMethod(Class<?> declaringClass, String name, Class<?>... parameterTypes) {
        return MethodGroup.of(declaringClass).filterDeclared(declaringClass).methodAllList().stream()
                .filter(identify -> identify.access().method().getName().equals(name))
                .filter(identify -> Arrays.equals(identify.access().method().getParameterTypes(), parameterTypes))
                .findFirst()
                .orElseThrow();
    }

    /**
     * FT-001：无参方法按名查询返回不同有效索引。
     */
    @Test
    void ft001QueryNoArgMethods() {
        MethodAccessors accessors = accessors(MethodEntity.class);
        int intIndex = accessors.indexOfNameAndParams("getInt");
        int voidIndex = accessors.indexOfNameAndParams("voidMethod");
        assertTrue(intIndex >= 0);
        assertTrue(voidIndex >= 0);
        assertNotEquals(intIndex, voidIndex);
    }

    /**
     * FT-002：多参方法按名与参数类型查询返回有效索引。
     */
    @Test
    void ft002QueryMultiArgMethod() {
        assertTrue(unifiedIndex(MethodEntity.class, "addTwoInts", int.class, int.class) >= 0);
    }

    /**
     * FT-003：查询不存在的方法名返回 -1。
     */
    @Test
    void ft003QueryMissingMethod() {
        assertEquals(-1, accessors(MethodEntity.class).indexOfNameAndParams("notExist"));
    }

    /**
     * FT-004：当前类 public 实例方法可调用。
     */
    @Test
    void ft004CurrentClassPublicMethod() {
        MethodChildEntity entity = new MethodChildEntity();
        assertEquals("child-public", invoker(MethodChildEntity.class)
                .invoke0(localIndex(MethodChildEntity.class, "childPublic"), entity));
    }

    /**
     * FT-005：当前类 private 实例方法可索引、可调用。
     */
    @Test
    void ft005CurrentClassPrivateMethod() {
        int index = localIndex(MethodChildEntity.class, "childPrivate");
        assertTrue(index >= 0);
        assertEquals("child-private", invoker(MethodChildEntity.class)
                .invoke0(index, new MethodChildEntity()));
    }

    /**
     * FT-006：父类 protected / 包私有实例方法经基础 invoker 可调用。
     */
    @Test
    void ft006ParentNonPublicMethods() {
        MethodChildEntity entity = new MethodChildEntity();
        assertEquals("parent-protected", invoker(MethodParentEntity.class)
                .invoke0(localIndex(MethodParentEntity.class, "parentProtected"), entity));
        assertEquals("parent-default", invoker(MethodParentEntity.class)
                .invoke0(localIndex(MethodParentEntity.class, "parentDefault"), entity));
    }

    /**
     * FT-007：父类各权限方法均可按名定位，覆写方法命中子类实现。
     */
    @Test
    void ft007ParentMethodsAllPermissions() {
        MethodAccessors accessors = accessors(MethodChildEntity.class);
        MethodChildEntity entity = new MethodChildEntity();
        assertEquals("child-override-parentPublic",
                accessors.invoke0(accessors.indexOfNameAndParams("parentPublic"), entity));
        assertEquals("parent-protected",
                accessors.invoke0(accessors.indexOfNameAndParams("parentProtected"), entity));
        assertEquals("parent-default",
                accessors.invoke0(accessors.indexOfNameAndParams("parentDefault"), entity));
        assertEquals("parent-private",
                accessors.invoke0(accessors.indexOfNameAndParams("parentPrivate"), entity));
    }

    /**
     * FT-008：父类 private 方法随继承链进入统一索引。
     */
    @Test
    void ft008ParentPrivateMethodIndexable() {
        assertTrue(unifiedIndex(MethodChildEntity.class, "parentPrivate") >= 0);
    }

    /**
     * FT-009：父类四种权限方法均可批量查询。
     */
    @Test
    void ft009ParentMethodsAllIndexable() {
        MethodAccessors accessors = accessors(MethodChildEntity.class);
        for (String name : new String[]{"parentPublic", "parentProtected", "parentDefault", "parentPrivate"}) {
            assertTrue(accessors.indexOfNameAndParams(name) >= 0, name);
        }
    }

    /**
     * FT-012：static 方法不入索引。
     */
    @Test
    void ft012StaticMethodExcluded() {
        assertEquals(-1, accessors(MethodParentEntity.class).indexOfNameAndParams("parentStatic"));
    }

    /**
     * FT-013：未覆写的 Object 声明方法不入索引。
     */
    @Test
    void ft013ObjectMethodsExcluded() {
        MethodAccessors accessors = accessors(MethodEntity.class);
        for (String name : new String[]{"toString", "hashCode", "equals", "getClass"}) {
            assertEquals(-1, accessors.indexOfNameAndParams(name), name);
        }
    }

    /**
     * FT-014：Object.clone / Object.finalize 不入索引。
     */
    @Test
    void ft014CloneFinalizeExcluded() {
        MethodAccessors accessors = accessors(MethodEntity.class);
        assertEquals(-1, accessors.indexOfNameAndParams("clone"));
        assertEquals(-1, accessors.indexOfNameAndParams("finalize"));
    }

    /**
     * FT-015：子类自行覆写的根类型方法按普通方法进入索引并可调用。
     */
    @Test
    void ft015OverriddenObjectMethodsIncluded() {
        MethodAccessors accessors = accessors(SameSignatureChildEntity.class);
        SameSignatureChildEntity entity = new SameSignatureChildEntity();
        assertTrue(accessors.indexOfNameAndParams("toString") >= 0);
        assertTrue(accessors.indexOfNameAndParams("hashCode") >= 0);
        assertTrue(accessors.indexOfNameAndParams("equals", Object.class) >= 0);
        assertEquals("child-toString", accessors.invoke0(accessors.indexOfNameAndParams("toString"), entity));
        assertEquals(42, accessors.invoke0(accessors.indexOfNameAndParams("hashCode"), entity));
        assertEquals(Boolean.TRUE, accessors.invoke(accessors.indexOfNameAndParams("equals", Object.class), entity, entity));
    }

    /**
     * FT-016：同签名方法只保留子类声明；父类方法对象在本类型访问器上返回 -1，经父类访问器可定位并按虚分派调用。
     */
    @Test
    void ft016SameSignatureChildWins() throws Exception {
        MethodGroup group = MethodGroup.of(SameSignatureChildEntity.class);
        for (String name : new String[]{"parentPublic", "parentProtected", "parentDefault", "parentPrivate", "parentToString"}) {
            List<MethodIdentify> matches = group.methodAllList().stream()
                    .filter(identify -> identify.access().method().getName().equals(name))
                    .toList();
            assertEquals(1, matches.size(), name);
            assertSame(SameSignatureChildEntity.class, matches.get(0).access().method().getDeclaringClass(), name);
        }

        MethodAccessors accessors = accessors(SameSignatureChildEntity.class);
        SameSignatureChildEntity entity = new SameSignatureChildEntity();
        assertEquals("child-parentPublic",
                accessors.invoke0(accessors.indexOfNameAndParams("parentPublic"), entity));

        Method childMethod = SameSignatureChildEntity.class.getDeclaredMethod("parentPublic");
        Method parentMethod = MethodParentEntity.class.getDeclaredMethod("parentPublic");
        int childIndex = accessors.indexOfMethod(childMethod);
        assertEquals(accessors.indexOfNameAndParams("parentPublic"), childIndex);
        assertEquals(-1, accessors.indexOfMethod(parentMethod), "父类同签名声明不入子类索引");
        assertEquals("child-parentPublic", accessors.invoke0(childIndex, entity));

        MethodAccessors parentAccessors = accessors(MethodParentEntity.class);
        int parentOwnIndex = parentAccessors.indexOfMethod(parentMethod);
        assertTrue(parentOwnIndex >= 0, "父类自身访问器应能定位其声明");
        assertEquals("child-parentPublic", parentAccessors.invoke0(parentOwnIndex, entity));
    }

    /**
     * FT-017：final 实例方法可索引、可调用。
     */
    @Test
    void ft017FinalMethod() {
        assertEquals("parent-final", invoker(MethodParentEntity.class)
                .invoke0(localIndex(MethodParentEntity.class, "parentFinal"), new MethodParentEntity()));
    }

    /**
     * FT-018：abstract 方法可索引并分派到具体子类实现。
     */
    @Test
    void ft018AbstractMethod() {
        assertTrue(unifiedIndex(ConcreteModifierEntity.class, "abstractMethod") >= 0);
        assertEquals("concrete-abstract", invoker(ModifierMethodEntity.class)
                .invoke0(localIndex(ModifierMethodEntity.class, "abstractMethod"), new ConcreteModifierEntity()));
    }

    /**
     * FT-019：native 方法只断言可索引，不调用。
     */
    @Test
    void ft019NativeMethodIndexable() {
        assertTrue(unifiedIndex(ModifierMethodEntity.class, "nativeMethod") >= 0);
    }

    /**
     * FT-020：桥接方法与真实方法各占索引、均可调用。
     */
    @Test
    void ft020BridgeMethodIncluded() {
        MethodAccessors accessors = accessors(BridgeEntity.class);
        int bridgeIndex = accessors.indexOfNameAndParams("apply", Object.class);
        int realIndex = accessors.indexOfNameAndParams("apply", String.class);
        assertTrue(bridgeIndex >= 0);
        assertTrue(realIndex >= 0);
        assertNotEquals(bridgeIndex, realIndex);
        assertEquals(4, accessors.invoke(bridgeIndex, new BridgeEntity(), (Object) "abcd"));
        assertEquals(4, accessors.invoke(realIndex, new BridgeEntity(), "abcd"));
    }

    /**
     * FT-021：重载方法按参数类型精确匹配，三个索引互不相同。
     */
    @Test
    void ft021OverloadExactMatch() {
        MethodAccessors accessors = accessors(OverloadEntity.class);
        int intIndex = accessors.indexOfNameAndParams("process", int.class);
        int stringIndex = accessors.indexOfNameAndParams("process", String.class);
        int twoArgIndex = accessors.indexOfNameAndParams("process", int.class, String.class);
        assertTrue(intIndex >= 0 && stringIndex >= 0 && twoArgIndex >= 0);
        assertTrue(intIndex != stringIndex && intIndex != twoArgIndex && stringIndex != twoArgIndex);
    }

    /**
     * FT-022：参数类型不做自动拓宽，long 参数查询返回 -1。
     */
    @Test
    void ft022OverloadTypeNameMismatch() {
        assertEquals(-1, accessors(OverloadEntity.class).indexOfNameAndParams("process", long.class));
    }

    /**
     * FT-023：参数顺序颠倒时返回 -1。
     */
    @Test
    void ft023OverloadParameterOrderMismatch() {
        assertEquals(-1, accessors(OverloadEntity.class).indexOfNameAndParams("process", String.class, int.class));
    }

    /**
     * FT-024：intInvoke 调用 int 返回方法。
     */
    @Test
    void ft024IntInvoke() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeInt1(localIndex(MethodEntity.class, "setInt", int.class), entity, 100);
        assertEquals(100, invoker.intInvoke0(localIndex(MethodEntity.class, "getInt"), entity));
        assertEquals(150, invoker.intInvoke(localIndex(MethodEntity.class, "addInt", int.class), entity, 50));
    }

    /**
     * FT-025：longInvoke 调用 long 返回方法。
     */
    @Test
    void ft025LongInvoke() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeLong1(localIndex(MethodEntity.class, "setLong", long.class), entity, 1000L);
        assertEquals(1000L, invoker.longInvoke0(localIndex(MethodEntity.class, "getLong"), entity));
        assertEquals(1500L, invoker.longInvoke(localIndex(MethodEntity.class, "addLong", long.class), entity, 500L));
    }

    /**
     * FT-026：floatInvoke / doubleInvoke 精度无损。
     */
    @Test
    void ft026FloatDoubleInvoke() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeFloat1(localIndex(MethodEntity.class, "setFloat", float.class), entity, 3.14f);
        invoker.invokeDouble1(localIndex(MethodEntity.class, "setDouble", double.class), entity, 2.71828);
        assertEquals(3.14f, invoker.floatInvoke0(localIndex(MethodEntity.class, "getFloat"), entity), 0.0001f);
        assertEquals(2.71828, invoker.doubleInvoke0(localIndex(MethodEntity.class, "getDouble"), entity), 0.000001);
    }

    /**
     * FT-027：booleanInvoke 正确返回 boolean。
     */
    @Test
    void ft027BooleanInvoke() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeBoolean1(localIndex(MethodEntity.class, "setBoolean", boolean.class), entity, true);
        assertTrue(invoker.booleanInvoke0(localIndex(MethodEntity.class, "getBoolean"), entity));
        assertTrue(invoker.booleanInvoke(localIndex(MethodEntity.class, "isEven", int.class), entity, 4));
        assertFalse(invoker.booleanInvoke(localIndex(MethodEntity.class, "isEven", int.class), entity, 5));
    }

    /**
     * FT-028：byteInvoke / shortInvoke / charInvoke 类型与值正确。
     */
    @Test
    void ft028ByteShortCharInvoke() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeByte1(localIndex(MethodEntity.class, "setByte", byte.class), entity, (byte) 42);
        invoker.invokeShort1(localIndex(MethodEntity.class, "setShort", short.class), entity, (short) 51);
        invoker.invokeChar1(localIndex(MethodEntity.class, "setChar", char.class), entity, 'B');
        assertEquals((byte) 42, invoker.byteInvoke0(localIndex(MethodEntity.class, "getByte"), entity));
        assertEquals((short) 51, invoker.shortInvoke0(localIndex(MethodEntity.class, "getShort"), entity));
        assertEquals('B', invoker.charInvoke0(localIndex(MethodEntity.class, "getChar"), entity));
    }

    /**
     * FT-029：特化返回值入口与通用入口结果相等。
     */
    @Test
    void ft029IntInvokeMatchesInvoke() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invoke1(localIndex(MethodEntity.class, "setInt", int.class), entity, 42);
        int index = localIndex(MethodEntity.class, "getInt");
        assertEquals(invoker.invoke0(index, entity), invoker.intInvoke0(index, entity));
    }

    /**
     * FT-030：通用 invoke 调用 void 方法返回 null。
     */
    @Test
    void ft030VoidInvokeReturnsNull() {
        assertNull(invoker(MethodEntity.class)
                .invoke0(localIndex(MethodEntity.class, "voidMethod"), new MethodEntity()));
    }

    /**
     * FT-031：通用 invoke 调用引用返回类型方法。
     */
    @Test
    void ft031ReferenceInvoke() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invoke1(localIndex(MethodEntity.class, "setString", String.class), entity, "test");
        invoker.invoke1(localIndex(MethodEntity.class, "setInteger", Integer.class), entity, 7);
        assertEquals("test", invoker.invoke0(localIndex(MethodEntity.class, "getString"), entity));
        assertEquals(7, invoker.invoke0(localIndex(MethodEntity.class, "getInteger"), entity));
    }

    /**
     * FT-032：int / long / float / double 单参特化入口正确传参。
     */
    @Test
    void ft032PrimitiveArgInvokes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        assertNull(invoker.invokeInt1(localIndex(MethodEntity.class, "setInt", int.class), entity, 100));
        assertNull(invoker.invokeLong1(localIndex(MethodEntity.class, "setLong", long.class), entity, 1000L));
        assertNull(invoker.invokeFloat1(localIndex(MethodEntity.class, "setFloat", float.class), entity, 3.14f));
        assertNull(invoker.invokeDouble1(localIndex(MethodEntity.class, "setDouble", double.class), entity, 2.71828));
        assertEquals(150, invoker.invokeInt1(localIndex(MethodEntity.class, "addInt", int.class), entity, 50));
    }

    /**
     * FT-033：boolean / byte / short / char 单参特化入口正确传参。
     */
    @Test
    void ft033MorePrimitiveArgInvokes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        assertNull(invoker.invokeBoolean1(localIndex(MethodEntity.class, "setBoolean", boolean.class), entity, true));
        assertNull(invoker.invokeByte1(localIndex(MethodEntity.class, "setByte", byte.class), entity, (byte) 42));
        assertNull(invoker.invokeShort1(localIndex(MethodEntity.class, "setShort", short.class), entity, (short) 123));
        assertNull(invoker.invokeChar1(localIndex(MethodEntity.class, "setChar", char.class), entity, 'A'));
        assertEquals((byte) 11, invoker.invokeByte1(localIndex(MethodEntity.class, "incrementByte", byte.class), entity, (byte) 10));
    }

    /**
     * FT-034：特化参数入口与通用 invoke1 结果一致。
     */
    @Test
    void ft034IntArgInvokeMatchesInvoke1() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        int index = localIndex(MethodEntity.class, "addInt", int.class);
        assertEquals(invoker.invoke1(index, entity, 50), invoker.invokeInt1(index, entity, 50));
    }

    /**
     * FT-035：0 参、1 参使用定长入口，2~5 参使用通用入口。
     */
    @Test
    void ft035SpecializedInvokes() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        assertNull(invoker.invoke0(localIndex(MethodEntity.class, "voidMethod"), entity));
        assertEquals(3, invoker.invoke1(localIndex(MethodEntity.class, "addInt", int.class), entity, 3));
        assertEquals(30, invoker.invoke(localIndex(MethodEntity.class, "addTwoInts", int.class, int.class),
                entity, 10, 20));
        assertEquals(6.0, invoker.invoke(localIndex(MethodEntity.class, "addThreeDoubles",
                double.class, double.class, double.class), entity, 1.0, 2.0, 3.0));
        assertEquals(10, invoker.invoke(localIndex(MethodEntity.class, "addFourInts",
                int.class, int.class, int.class, int.class), entity, 1, 2, 3, 4));
        assertEquals(15, invoker.invoke(localIndex(MethodEntity.class, "addFiveInts",
                int.class, int.class, int.class, int.class, int.class), entity, 1, 2, 3, 4, 5));
    }

    /**
     * FT-036：8 参全基本类型方法经通用 invoke 调用。
     */
    @Test
    void ft036MoreThanFiveArguments() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        Class<?>[] types = {byte.class, short.class, int.class, long.class, float.class, double.class, boolean.class, char.class};
        assertNull(invoker.invoke(localIndex(MethodEntity.class, "setAllPrimitives", types), entity,
                (byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A'));
        assertEquals((byte) 1, invoker.byteInvoke0(localIndex(MethodEntity.class, "getByte"), entity));
        assertEquals((short) 2, invoker.shortInvoke0(localIndex(MethodEntity.class, "getShort"), entity));
        assertEquals(3, invoker.intInvoke0(localIndex(MethodEntity.class, "getInt"), entity));
        assertEquals(4L, invoker.longInvoke0(localIndex(MethodEntity.class, "getLong"), entity));
        assertEquals(5.0f, invoker.floatInvoke0(localIndex(MethodEntity.class, "getFloat"), entity));
        assertEquals(6.0, invoker.doubleInvoke0(localIndex(MethodEntity.class, "getDouble"), entity));
        assertTrue(invoker.booleanInvoke0(localIndex(MethodEntity.class, "getBoolean"), entity));
        assertEquals('A', invoker.charInvoke0(localIndex(MethodEntity.class, "getChar"), entity));
    }

    /**
     * FT-037：0 参方法两种 invoke 签名等价。
     */
    @Test
    void ft037ZeroArgInvokeSignatures() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invoke1(localIndex(MethodEntity.class, "setInt", int.class), entity, 42);
        int index = localIndex(MethodEntity.class, "getInt");
        assertEquals(invoker.invoke0(index, entity), invoker.invoke(index, entity, new Object[]{}));
    }

    /**
     * FT-038：同一目标类连续取得访问器后索引与调用结果一致。
     */
    @Test
    void ft038RepeatedOfKeepsSemantics() {
        Optional<MethodAccessors> first = MethodAccessors.of(MethodEntity.class);
        Optional<MethodAccessors> second = MethodAccessors.of(MethodEntity.class);
        assertTrue(first.isPresent() && second.isPresent());
        MethodAccessors firstValue = first.orElseThrow();
        MethodAccessors secondValue = second.orElseThrow();
        int index = firstValue.indexOfNameAndParams("getInt");
        assertEquals(index, secondValue.indexOfNameAndParams("getInt"));
        MethodEntity entity = new MethodEntity();
        firstValue.invokeInt1(firstValue.indexOfNameAndParams("setInt", int.class), entity, 38);
        assertEquals(38, secondValue.intInvoke0(index, entity));
    }

    /**
     * FT-039：两条基础实现路径对同一方法调用返回一致结果。
     */
    @Test
    void ft039TwoPathsReturnSameValue() {
        MethodEntity entity = new MethodEntity();
        invoker(MethodEntity.class).invokeInt1(localIndex(MethodEntity.class, "setValue", int.class), entity, 39);
        assertEquals(39, invoker(MethodEntity.class).intInvoke0(localIndex(MethodEntity.class, "getValue"), entity));
    }

    /**
     * FT-040：聚合层按统一索引调用方法与直接调用一致。
     */
    @Test
    void ft040AggregatedInvokeByUnifiedIndex() {
        MethodAccessors accessors = accessors(MethodEntity.class);
        MethodEntity entity = new MethodEntity();
        assertEquals(40, accessors.invoke(accessors.indexOfNameAndParams("addTwoInts", int.class, int.class),
                entity, 20, 20));
    }

    /**
     * FT-041：回退目标类通过聚合层仍可正常调用，API 不变。
     */
    @Test
    void ft041FallbackTargetStillInvokable() {
        Optional<MethodAccessors> holder = MethodAccessors.of(SpecialSignatureEntity.class);
        assertTrue(holder.isPresent());
        MethodAccessors accessors = holder.orElseThrow();
        int index = accessors.indexOfNameAndParams("m000");
        assertTrue(index >= 0);
        assertEquals("v0", accessors.invoke0(index, new SpecialSignatureEntity()));
    }

    /**
     * FT-042：无实例方法的目标类返回空 Optional。
     */
    @Test
    void ft042NoMethodsReturnsEmptyOptional() {
        assertTrue(MethodAccessors.of(NoMethodEntity.class).isEmpty());
    }

    /**
     * FT-043：父类 private / protected 方法按声明类路由调用。
     */
    @Test
    void ft043ParentMethodRouting() {
        MethodAccessors accessors = accessors(RouteChildEntity.class);
        RouteChildEntity entity = new RouteChildEntity();
        assertEquals("parent-private", accessors.invoke0(accessors.indexOfNameAndParams("parentPrivate"), entity));
        assertEquals("parent-protected", accessors.invoke0(accessors.indexOfNameAndParams("parentProtected"), entity));
    }

    /**
     * FT-044：接口默认方法按接口声明类路由调用。
     */
    @Test
    void ft044InterfaceDefaultMethodRouting() {
        MethodAccessors accessors = accessors(DefaultMethodImplEntity.class);
        assertEquals("default-method", accessors.invoke0(
                accessors.indexOfNameAndParams("defaultMethod"), new DefaultMethodImplEntity()));
    }

    /**
     * FT-045：目标方法自身异常经基础路径与聚合层均原样透出。
     */
    @Test
    void ft045BusinessExceptionPropagatesUnchanged() {
        ExplodingMethodEntity entity = new ExplodingMethodEntity();
        BusinessBoomException direct = assertThrows(BusinessBoomException.class, entity::boom);

        BusinessBoomException basePath = assertThrows(BusinessBoomException.class,
                () -> invoker(ExplodingMethodEntity.class)
                        .invoke0(localIndex(ExplodingMethodEntity.class, "boom"), entity));
        assertEquals(direct.getMessage(), basePath.getMessage());

        MethodAccessors accessors = accessors(ExplodingMethodEntity.class);
        BusinessBoomException aggregated = assertThrows(BusinessBoomException.class,
                () -> accessors.invoke0(accessors.indexOfNameAndParams("boom"), entity));
        assertEquals(direct.getMessage(), aggregated.getMessage());
    }

    /**
     * FT-046：返回类型不符时返回 -1，返回类型匹配时返回有效索引。
     */
    @Test
    void ft046ReturnTypeConstraint() {
        MethodAccessors accessors = accessors(MethodEntity.class);
        assertEquals(-1, accessors.indexOfNameAndReturnType("getInt", String.class));
        assertTrue(accessors.indexOfNameAndReturnType("getInt", int.class) >= 0);
    }

    /** FT-047：0～5 参桶各只有一个方法时，定长与通用入口均按原局部索引正确调用。 */
    @Test
    void ft047SingleMemberParameterBucketsDispatchByIndex() {
        SingleArityMethodsEntity entity = new SingleArityMethodsEntity();
        RawMethodInvoker invoker = invoker(SingleArityMethodsEntity.class);

        assertEquals("zero", invoker.invoke0(
                localIndex(SingleArityMethodsEntity.class, "zeroArg"), entity));
        assertEquals("a", invoker.invoke1(
                localIndex(SingleArityMethodsEntity.class, "oneArg", String.class), entity, "a"));
        assertEquals("ab", invoker.invoke(
                localIndex(SingleArityMethodsEntity.class, "twoArg", String.class, String.class),
                entity, "a", "b"));
        assertEquals("abc", invoker.invoke(
                localIndex(SingleArityMethodsEntity.class, "threeArg",
                        String.class, String.class, String.class), entity, "a", "b", "c"));
        assertEquals("abcd", invoker.invoke(
                localIndex(SingleArityMethodsEntity.class, "fourArg",
                        String.class, String.class, String.class, String.class),
                entity, "a", "b", "c", "d"));
        assertEquals("abcde", invoker.invoke(
                localIndex(SingleArityMethodsEntity.class, "fiveArg",
                        String.class, String.class, String.class, String.class, String.class),
                entity, "a", "b", "c", "d", "e"));
    }

    /**
     * FT-048：零参定长 intInvoke 返回 int。
     */
    @Test
    void ft048IntInvokeZeroArg() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeInt1(localIndex(MethodEntity.class, "setInt", int.class), entity, 48);
        assertEquals(48, invoker.intInvoke0(localIndex(MethodEntity.class, "getInt"), entity));
    }

    /**
     * FT-049：零参定长 longInvoke 返回 long。
     */
    @Test
    void ft049LongInvokeZeroArg() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeLong1(localIndex(MethodEntity.class, "setLong", long.class), entity, 49L);
        assertEquals(49L, invoker.longInvoke0(localIndex(MethodEntity.class, "getLong"), entity));
    }

    /**
     * FT-050：零参定长 floatInvoke 返回 float。
     */
    @Test
    void ft050FloatInvokeZeroArg() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeFloat1(localIndex(MethodEntity.class, "setFloat", float.class), entity, 50.5f);
        assertEquals(50.5f, invoker.floatInvoke0(localIndex(MethodEntity.class, "getFloat"), entity), 0.0001f);
    }

    /**
     * FT-051：零参定长 doubleInvoke 返回 double。
     */
    @Test
    void ft051DoubleInvokeZeroArg() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeDouble1(localIndex(MethodEntity.class, "setDouble", double.class), entity, 51.25);
        assertEquals(51.25, invoker.doubleInvoke0(localIndex(MethodEntity.class, "getDouble"), entity), 0.000001);
    }

    /**
     * FT-052：零参定长 booleanInvoke 返回 boolean。
     */
    @Test
    void ft052BooleanInvokeZeroArg() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeBoolean1(localIndex(MethodEntity.class, "setBoolean", boolean.class), entity, true);
        assertTrue(invoker.booleanInvoke0(localIndex(MethodEntity.class, "getBoolean"), entity));
    }

    /**
     * FT-053：零参定长 byteInvoke 返回 byte。
     */
    @Test
    void ft053ByteInvokeZeroArg() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeByte1(localIndex(MethodEntity.class, "setByte", byte.class), entity, (byte) 53);
        assertEquals((byte) 53, invoker.byteInvoke0(localIndex(MethodEntity.class, "getByte"), entity));
    }

    /**
     * FT-054：零参定长 shortInvoke 返回 short。
     */
    @Test
    void ft054ShortInvokeZeroArg() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeShort1(localIndex(MethodEntity.class, "setShort", short.class), entity, (short) 54);
        assertEquals((short) 54, invoker.shortInvoke0(localIndex(MethodEntity.class, "getShort"), entity));
    }

    /**
     * FT-055：零参定长 charInvoke 返回 char。
     */
    @Test
    void ft055CharInvokeZeroArg() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeChar1(localIndex(MethodEntity.class, "setChar", char.class), entity, 'Z');
        assertEquals('Z', invoker.charInvoke0(localIndex(MethodEntity.class, "getChar"), entity));
    }

    /**
     * FT-056：8 个零参定长入口与传零长数组的变长入口结果一致。
     */
    @Test
    void ft056ZeroArgEntriesMatchEmptyArray() {
        MethodEntity entity = new MethodEntity();
        RawMethodInvoker invoker = invoker(MethodEntity.class);
        invoker.invokeChar1(localIndex(MethodEntity.class, "setChar", char.class), entity, 'Y');
        Object[] empty = new Object[0];

        assertEquals(invoker.intInvoke(localIndex(MethodEntity.class, "getInt"), entity, empty),
                invoker.intInvoke0(localIndex(MethodEntity.class, "getInt"), entity));
        assertEquals(invoker.longInvoke(localIndex(MethodEntity.class, "getLong"), entity, empty),
                invoker.longInvoke0(localIndex(MethodEntity.class, "getLong"), entity));
        assertEquals(Float.compare(invoker.floatInvoke(localIndex(MethodEntity.class, "getFloat"), entity, empty),
                        invoker.floatInvoke0(localIndex(MethodEntity.class, "getFloat"), entity)),
                0);
        assertEquals(Double.compare(invoker.doubleInvoke(localIndex(MethodEntity.class, "getDouble"), entity, empty),
                        invoker.doubleInvoke0(localIndex(MethodEntity.class, "getDouble"), entity)),
                0);
        assertEquals(invoker.booleanInvoke(localIndex(MethodEntity.class, "getBoolean"), entity, empty),
                invoker.booleanInvoke0(localIndex(MethodEntity.class, "getBoolean"), entity));
        assertEquals(invoker.byteInvoke(localIndex(MethodEntity.class, "getByte"), entity, empty),
                invoker.byteInvoke0(localIndex(MethodEntity.class, "getByte"), entity));
        assertEquals(invoker.shortInvoke(localIndex(MethodEntity.class, "getShort"), entity, empty),
                invoker.shortInvoke0(localIndex(MethodEntity.class, "getShort"), entity));
        assertEquals(invoker.charInvoke(localIndex(MethodEntity.class, "getChar"), entity, empty),
                invoker.charInvoke0(localIndex(MethodEntity.class, "getChar"), entity));
    }

    /**
     * FT-057：父类声明的零参 int 方法经子类聚合对象按统一索引调用成功。
     */
    @Test
    void ft057ZeroArgEntryRoutesToParentDeclaration() {
        MethodAccessors accessors = accessors(PrimitiveZeroArgChildEntity.class);
        PrimitiveZeroArgChildEntity entity = new PrimitiveZeroArgChildEntity();
        int unifiedIndex = accessors.indexOfNameAndParams("parentIntValue");
        assertEquals(1, unifiedIndex);
        assertEquals(0, localIndex(PrimitiveZeroArgParentEntity.class, "parentIntValue"));
        assertEquals(57, accessors.intInvoke0(unifiedIndex, entity));
        assertEquals(57, accessors.intInvoke(unifiedIndex, entity, new Object[0]));
    }

    /**
     * FT-060：分片 fixture 的 int 零参定长入口按首、中、末索引调用均返回对应方法值，与变长入口一致。
     */
    @Test
    void ft060ShardedPrimitiveZeroArgEntryDispatchesAcrossLeaves() {
        RawMethodInvoker invoker = invoker(ShardedPrimitiveMethodEntity.class);
        ShardedPrimitiveMethodEntity entity = new ShardedPrimitiveMethodEntity();
        Object[] empty = new Object[0];
        String[] names = {"intValue0", "intValue20", "intValue39"};
        int[] expected = {0, 20, 39};
        for (int i = 0; i < names.length; i++) {
            int index = localIndex(ShardedPrimitiveMethodEntity.class, names[i]);
            assertEquals(expected[i], invoker.intInvoke0(index, entity));
            assertEquals(expected[i], invoker.intInvoke(index, entity, empty));
        }
    }

    /**
     * FT-061：零参定长入口索引落在本类型零参段外时回退变长入口，异常与本路径传零长数组一致。
     */
    @Test
    void ft061PrimitiveZeroArgEntryFallsBackOutsideSegment() {
        RawMethodInvoker invoker = invoker(ShardedPrimitiveMethodEntity.class);
        ShardedPrimitiveMethodEntity entity = new ShardedPrimitiveMethodEntity();
        int labelIndex = localIndex(ShardedPrimitiveMethodEntity.class, "label");
        IllegalArgumentException fixedEntry = assertThrows(IllegalArgumentException.class,
                () -> invoker.intInvoke0(labelIndex, entity));
        IllegalArgumentException varargsEntry = assertThrows(IllegalArgumentException.class,
                () -> invoker.intInvoke(labelIndex, entity, new Object[0]));
        assertEquals(varargsEntry.getClass(), fixedEntry.getClass());
        assertEquals(varargsEntry.getMessage(), fixedEntry.getMessage());
    }

    /**
     * FT-058：目标方法抛出的运行时异常经基础路径与聚合层均原样透出，不被包装。
     */
    @Test
    void ft058RuntimeExceptionPropagatesUnchanged() {
        ExplodingVariantsEntity entity = new ExplodingVariantsEntity();
        BusinessBoomException direct = assertThrows(BusinessBoomException.class, entity::boomRuntime);

        BusinessBoomException basePath = assertThrows(BusinessBoomException.class,
                () -> invoker(ExplodingVariantsEntity.class)
                        .invoke0(localIndex(ExplodingVariantsEntity.class, "boomRuntime"), entity));
        assertEquals(direct.getMessage(), basePath.getMessage());
        assertNull(basePath.getCause());

        MethodAccessors accessors = accessors(ExplodingVariantsEntity.class);
        BusinessBoomException aggregated = assertThrows(BusinessBoomException.class,
                () -> accessors.invoke0(accessors.indexOfNameAndParams("boomRuntime"), entity));
        assertEquals(direct.getMessage(), aggregated.getMessage());
        assertNull(aggregated.getCause());
    }

    /**
     * FT-059：目标方法抛出的 Error 经基础路径与聚合层均原样透出，不被转为 RuntimeException。
     */
    @Test
    void ft059ErrorPropagatesUnchanged() {
        ExplodingVariantsEntity entity = new ExplodingVariantsEntity();
        BusinessBoomError direct = assertThrows(BusinessBoomError.class, entity::boomError);

        BusinessBoomError basePath = assertThrows(BusinessBoomError.class,
                () -> invoker(ExplodingVariantsEntity.class)
                        .invoke0(localIndex(ExplodingVariantsEntity.class, "boomError"), entity));
        assertEquals(direct.getMessage(), basePath.getMessage());
        assertNull(basePath.getCause());

        MethodAccessors accessors = accessors(ExplodingVariantsEntity.class);
        BusinessBoomError aggregated = assertThrows(BusinessBoomError.class,
                () -> accessors.invoke0(accessors.indexOfNameAndParams("boomError"), entity));
        assertEquals(direct.getMessage(), aggregated.getMessage());
        assertNull(aggregated.getCause());
    }
}
