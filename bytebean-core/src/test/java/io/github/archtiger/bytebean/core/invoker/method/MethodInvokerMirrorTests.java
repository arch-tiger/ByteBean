package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.fixtures.method.*;
import io.github.archtiger.bytebean.core.fixtures.method.*;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 两条基础 MethodInvoker 实现路径共用的镜像用例集合（FT-001 ~ FT-037）。
 * <p>
 * 具体测试类只需提供对应实现路径的 invoker 工厂；用例与预期以
 * {@code docs/core/测试用例/MethodInvoker测试用例.md} 为准。
 */
abstract class MethodInvokerMirrorTests {

    /**
     * 返回指定声明类对应的基础 invoker。
     */
    protected abstract MethodInvoker invoker(Class<?> declaringClass);

    /**
     * 获取目标类的聚合访问器。
     */
    protected static MethodAccessors accessors(Class<?> targetClass) {
        return Objects.requireNonNull(MethodAccessors.of(targetClass)).value();
    }

    /**
     * 查询目标类的统一索引。
     */
    protected static int unifiedIndex(Class<?> targetClass, String name, Class<?>... parameterTypes) {
        return accessors(targetClass).indexOfNameAndParams(name, parameterTypes);
    }

    /**
     * 查询声明类局部索引，与基础 invoker 的索引空间保持一致。
     */
    protected static int localIndex(Class<?> declaringClass, String name, Class<?>... parameterTypes) {
        return MethodGroup.of(declaringClass).filterDeclared(declaringClass).methodAllList().stream()
                .filter(identify -> identify.access().method().getName().equals(name))
                .filter(identify -> Arrays.equals(identify.access().method().getParameterTypes(), parameterTypes))
                .findFirst()
                .map(MethodIdentify::index)
                .orElseThrow();
    }

    /**
     * FT-001：查询存在的无参方法返回有效索引，且返回 -1 代表不存在。
     */
    @Test
    void ft001QueryNoArgMethods() {
        MethodAccessors accessors = accessors(TestMethodEntity.class);
        assertTrue(accessors.indexOfNameAndParams("getInt") >= 0);
        assertTrue(accessors.indexOfNameAndParams("voidMethod") >= 0);
        assertFalse(accessors.indexOfNameAndParams("getInt") == accessors.indexOfNameAndParams("voidMethod"));
    }

    /**
     * FT-002：查询存在的多参方法返回有效索引。
     */
    @Test
    void ft002QueryMultiArgMethod() {
        assertTrue(accessors(TestMethodEntity.class)
                .indexOfNameAndParams("addTwoInts", int.class, int.class) >= 0);
    }

    /**
     * FT-003：查询不存在方法返回 -1，不抛异常。
     */
    @Test
    void ft003QueryMissingMethod() {
        MethodAccessors accessors = accessors(TestMethodEntity.class);
        assertEquals(-1, accessors.indexOfNameAndParams("notExist"));
    }

    /**
     * FT-004：当前类 public 方法可调用。
     */
    @Test
    void ft004CurrentClassPublicMethod() {
        MethodChildEntity entity = new MethodChildEntity();
        assertEquals("child-public", invoker(MethodChildEntity.class)
                .invoke(localIndex(MethodChildEntity.class, "childPublic"), entity));
    }

    /**
     * FT-005：当前类 private 方法可索引可调用。
     */
    @Test
    void ft005CurrentClassPrivateMethod() {
        MethodChildEntity entity = new MethodChildEntity();
        assertTrue(unifiedIndex(MethodChildEntity.class, "childPrivate") >= 0);
        assertEquals("child-private", invoker(MethodChildEntity.class)
                .invoke(localIndex(MethodChildEntity.class, "childPrivate"), entity));
    }

    /**
     * FT-006：父类 protected / 包私有方法可索引可调用。
     */
    @Test
    void ft006ParentNonPublicMethods() {
        MethodChildEntity entity = new MethodChildEntity();
        assertEquals("parent-protected", invoker(MethodParentEntity.class)
                .invoke(localIndex(MethodParentEntity.class, "parentProtected"), entity));
        assertEquals("parent-default", invoker(MethodParentEntity.class)
                .invoke(localIndex(MethodParentEntity.class, "parentDefault"), entity));
    }

    /**
     * FT-007：父类四种权限方法均可调用，覆写方法命中子类实现。
     */
    @Test
    void ft007ParentMethodsAllPermissions() {
        MethodChildEntity entity = new MethodChildEntity();
        assertEquals("child-override-parentPublic", invoker(MethodChildEntity.class)
                .invoke(localIndex(MethodChildEntity.class, "parentPublic"), entity));
        assertEquals("parent-protected", invoker(MethodParentEntity.class)
                .invoke(localIndex(MethodParentEntity.class, "parentProtected"), entity));
        assertEquals("parent-default", invoker(MethodParentEntity.class)
                .invoke(localIndex(MethodParentEntity.class, "parentDefault"), entity));
        assertEquals("parent-private", invoker(MethodParentEntity.class)
                .invoke(localIndex(MethodParentEntity.class, "parentPrivate"), entity));
    }

    /**
     * FT-008：父类 private 方法随继承可索引。
     */
    @Test
    void ft008ParentPrivateMethodIndexable() {
        assertTrue(unifiedIndex(MethodChildEntity.class, "parentPrivate") >= 0);
    }

    /**
     * FT-009：父类链四种权限方法索引均可查询。
     */
    @Test
    void ft009ParentMethodsAllIndexable() {
        MethodAccessors accessors = accessors(MethodChildEntity.class);
        for (String name : new String[]{"parentPublic", "parentProtected", "parentDefault", "parentPrivate"}) {
            assertTrue(accessors.indexOfNameAndParams(name) >= 0, name);
        }
    }

    /**
     * FT-012：static 方法不进索引。
     */
    @Test
    void ft012StaticMethodExcluded() {
        assertEquals(-1, accessors(MethodParentEntity.class).indexOfNameAndParams("parentStatic"));
    }

    /**
     * FT-013：Object 声明的方法不进索引。
     */
    @Test
    void ft013ObjectMethodsExcluded() {
        MethodAccessors accessors = accessors(TestMethodEntity.class);
        for (String name : new String[]{"toString", "hashCode", "equals", "getClass", "wait", "notify"}) {
            assertEquals(-1, accessors.indexOfNameAndParams(name), name);
        }
    }

    /**
     * FT-014：Object.clone / Object.finalize 不进索引。
     */
    @Test
    void ft014CloneFinalizeExcluded() {
        MethodAccessors accessors = accessors(TestMethodEntity.class);
        assertEquals(-1, accessors.indexOfNameAndParams("clone"));
        assertEquals(-1, accessors.indexOfNameAndParams("finalize"));
    }

    /**
     * FT-015：子类覆写的 Object 方法按普通方法处理。
     */
    @Test
    void ft015OverriddenObjectMethodsIncluded() {
        MethodAccessors accessors = accessors(SameSignatureChildEntity.class);
        assertTrue(accessors.indexOfNameAndParams("toString") >= 0);
        assertTrue(accessors.indexOfNameAndParams("hashCode") >= 0);
        assertTrue(accessors.indexOfNameAndParams("equals", Object.class) >= 0);
        assertEquals("child-toString", invoker(SameSignatureChildEntity.class)
                .invoke(localIndex(SameSignatureChildEntity.class, "toString"), new SameSignatureChildEntity()));
    }

    /**
     * FT-016：父子同签名方法全部进入索引，子类声明排在父类之前，按名查询命中子类实现。
     */
    @Test
    void ft016SameSignatureChildWins() {
        MethodGroup group = MethodGroup.of(SameSignatureChildEntity.class);
        for (String name : new String[]{"parentPublic", "parentProtected", "parentDefault", "parentPrivate", "parentToString"}) {
            List<MethodIdentify> matches = group.methodAllList().stream()
                    .filter(identify -> identify.access().method().getName().equals(name))
                    .toList();
            assertEquals(2, matches.size(), name);
            assertSame(SameSignatureChildEntity.class, matches.get(0).access().method().getDeclaringClass(), name);
            assertSame(MethodParentEntity.class, matches.get(1).access().method().getDeclaringClass(), name);
        }
        SameSignatureChildEntity entity = new SameSignatureChildEntity();
        assertEquals("child-parentPublic", invoker(SameSignatureChildEntity.class)
                .invoke(localIndex(SameSignatureChildEntity.class, "parentPublic"), entity));
        assertEquals("child-parentProtected", invoker(SameSignatureChildEntity.class)
                .invoke(localIndex(SameSignatureChildEntity.class, "parentProtected"), entity));
        assertEquals("child-parentDefault", invoker(SameSignatureChildEntity.class)
                .invoke(localIndex(SameSignatureChildEntity.class, "parentDefault"), entity));
        assertEquals("child-parentPrivate", invoker(SameSignatureChildEntity.class)
                .invoke(localIndex(SameSignatureChildEntity.class, "parentPrivate"), entity));
        assertEquals("child-parentToString", invoker(SameSignatureChildEntity.class)
                .invoke(localIndex(SameSignatureChildEntity.class, "parentToString"), entity));
    }

    /**
     * FT-017：final 方法可索引可调用。
     */
    @Test
    void ft017FinalMethod() {
        assertEquals("parent-final", invoker(MethodParentEntity.class)
                .invoke(localIndex(MethodParentEntity.class, "parentFinal"), new MethodParentEntity()));
    }

    /**
     * FT-018：abstract 方法进入索引并分派到具体子类实现。
     */
    @Test
    void ft018AbstractMethod() {
        assertTrue(unifiedIndex(ConcreteModifierEntity.class, "abstractMethod") >= 0);
        assertEquals("concrete-abstract", invoker(ModifierMethodEntity.class)
                .invoke(localIndex(ModifierMethodEntity.class, "abstractMethod"), new ConcreteModifierEntity()));
    }

    /**
     * FT-019：native 方法可索引。
     */
    @Test
    void ft019NativeMethodIndexable() {
        assertTrue(unifiedIndex(ModifierMethodEntity.class, "nativeMethod") >= 0);
    }

    /**
     * FT-020：桥接 / synthetic 方法不进索引，真实业务方法仍可查询。
     */
    @Test
    void ft020BridgeMethodExcluded() {
        MethodAccessors accessors = accessors(BridgeEntity.class);
        assertEquals(-1, accessors.indexOfNameAndParams("apply", Object.class));
        assertTrue(accessors.indexOfNameAndParams("apply", String.class) >= 0);
    }

    /**
     * FT-021：重载方法按参数类型精确匹配。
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
     * FT-022：只匹配方法名不匹配参数类型返回 -1。
     */
    @Test
    void ft022OverloadTypeNameMismatch() {
        assertEquals(-1, accessors(OverloadEntity.class).indexOfNameAndParams("process", long.class));
    }

    /**
     * FT-023：参数数组顺序影响匹配结果。
     */
    @Test
    void ft023OverloadParameterOrderMismatch() {
        assertEquals(-1, accessors(OverloadEntity.class).indexOfNameAndParams("process", String.class, int.class));
    }

    /**
     * FT-024：intInvoke 正确返回 int。
     */
    @Test
    void ft024IntInvoke() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        invoker.invoke1(localIndex(TestMethodEntity.class, "setInt", int.class), entity, 100);
        assertEquals(100, invoker.intInvoke(localIndex(TestMethodEntity.class, "getInt"), entity));
        assertEquals(150, invoker.intInvoke(localIndex(TestMethodEntity.class, "addInt", int.class), entity, 50));
    }

    /**
     * FT-025：longInvoke 正确返回 long。
     */
    @Test
    void ft025LongInvoke() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        invoker.invoke1(localIndex(TestMethodEntity.class, "setLong", long.class), entity, 1000L);
        assertEquals(1000L, invoker.longInvoke(localIndex(TestMethodEntity.class, "getLong"), entity));
        assertEquals(1500L, invoker.longInvoke(localIndex(TestMethodEntity.class, "addLong", long.class), entity, 500L));
    }

    /**
     * FT-026：floatInvoke / doubleInvoke 正确返回浮点值。
     */
    @Test
    void ft026FloatDoubleInvoke() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        invoker.invoke1(localIndex(TestMethodEntity.class, "setFloat", float.class), entity, 3.14f);
        invoker.invoke1(localIndex(TestMethodEntity.class, "setDouble", double.class), entity, 2.71828);
        assertEquals(3.14f, invoker.floatInvoke(localIndex(TestMethodEntity.class, "getFloat"), entity), 0.0001f);
        assertEquals(2.71828, invoker.doubleInvoke(localIndex(TestMethodEntity.class, "getDouble"), entity), 0.000001);
    }

    /**
     * FT-027：booleanInvoke 正确返回 boolean。
     */
    @Test
    void ft027BooleanInvoke() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        invoker.invoke1(localIndex(TestMethodEntity.class, "setBoolean", boolean.class), entity, true);
        assertTrue(invoker.booleanInvoke(localIndex(TestMethodEntity.class, "getBoolean"), entity));
        assertTrue(invoker.booleanInvoke(localIndex(TestMethodEntity.class, "isEven", int.class), entity, 4));
        assertFalse(invoker.booleanInvoke(localIndex(TestMethodEntity.class, "isEven", int.class), entity, 5));
    }

    /**
     * FT-028：byteInvoke / shortInvoke / charInvoke 返回对应类型。
     */
    @Test
    void ft028ByteShortCharInvoke() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        invoker.invokeByte1(localIndex(TestMethodEntity.class, "setByte", byte.class), entity, (byte) 42);
        invoker.invokeShort1(localIndex(TestMethodEntity.class, "setShort", short.class), entity, (short) 51);
        invoker.invokeChar1(localIndex(TestMethodEntity.class, "setChar", char.class), entity, 'B');
        assertEquals((byte) 42, invoker.byteInvoke(localIndex(TestMethodEntity.class, "getByte"), entity));
        assertEquals((short) 51, invoker.shortInvoke(localIndex(TestMethodEntity.class, "getShort"), entity));
        assertEquals('B', invoker.charInvoke(localIndex(TestMethodEntity.class, "getChar"), entity));
    }

    /**
     * FT-029：基本类型返回值 API 与通用 invoke 结果一致。
     */
    @Test
    void ft029IntInvokeMatchesInvoke() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        invoker.invoke1(localIndex(TestMethodEntity.class, "setInt", int.class), entity, 42);
        int index = localIndex(TestMethodEntity.class, "getInt");
        assertEquals(invoker.invoke(index, entity), invoker.intInvoke(index, entity));
    }

    /**
     * FT-030：通用 invoke 调用 void 方法返回 null。
     */
    @Test
    void ft030VoidInvokeReturnsNull() {
        assertNull(invoker(TestMethodEntity.class)
                .invoke(localIndex(TestMethodEntity.class, "voidMethod"), new TestMethodEntity()));
    }

    /**
     * FT-031：通用 invoke 调用引用类型返回值方法。
     */
    @Test
    void ft031ReferenceInvoke() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        invoker.invoke1(localIndex(TestMethodEntity.class, "setString", String.class), entity, "test");
        invoker.invoke1(localIndex(TestMethodEntity.class, "setInteger", Integer.class), entity, 7);
        assertEquals("test", invoker.invoke(localIndex(TestMethodEntity.class, "getString"), entity));
        assertEquals(7, invoker.invoke(localIndex(TestMethodEntity.class, "getInteger"), entity));
    }

    /**
     * FT-032：基本类型参数单参特化 API 正确传参。
     */
    @Test
    void ft032PrimitiveArgInvokes() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        assertNull(invoker.invokeInt1(localIndex(TestMethodEntity.class, "setInt", int.class), entity, 100));
        assertNull(invoker.invokeLong1(localIndex(TestMethodEntity.class, "setLong", long.class), entity, 1000L));
        assertNull(invoker.invokeFloat1(localIndex(TestMethodEntity.class, "setFloat", float.class), entity, 3.14f));
        assertNull(invoker.invokeDouble1(localIndex(TestMethodEntity.class, "setDouble", double.class), entity, 2.71828));
        assertEquals(150, invoker.invokeInt1(localIndex(TestMethodEntity.class, "addInt", int.class), entity, 50));
    }

    /**
     * FT-033：boolean / byte / short / char 单参特化 API 正确传参。
     */
    @Test
    void ft033MorePrimitiveArgInvokes() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        assertNull(invoker.invokeBoolean1(localIndex(TestMethodEntity.class, "setBoolean", boolean.class), entity, true));
        assertNull(invoker.invokeByte1(localIndex(TestMethodEntity.class, "setByte", byte.class), entity, (byte) 42));
        assertNull(invoker.invokeShort1(localIndex(TestMethodEntity.class, "setShort", short.class), entity, (short) 123));
        assertNull(invoker.invokeChar1(localIndex(TestMethodEntity.class, "setChar", char.class), entity, 'A'));
        assertEquals((byte) 11, invoker.invokeByte1(localIndex(TestMethodEntity.class, "incrementByte", byte.class), entity, (byte) 10));
    }

    /**
     * FT-034：基本类型参数 API 与通用 invoke1 结果一致。
     */
    @Test
    void ft034IntArgInvokeMatchesInvoke1() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        int index = localIndex(TestMethodEntity.class, "addInt", int.class);
        assertEquals(invoker.invoke1(index, entity, 50), invoker.invokeInt1(index, entity, 50));
    }

    /**
     * FT-035：0~5 参方法使用对应特化 invoke。
     */
    @Test
    void ft035SpecializedInvokes() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        assertNull(invoker.invoke(localIndex(TestMethodEntity.class, "voidMethod"), entity));
        assertEquals(3, invoker.invoke1(localIndex(TestMethodEntity.class, "addInt", int.class), entity, 3));
        assertEquals(30, invoker.invoke2(localIndex(TestMethodEntity.class, "addTwoInts", int.class, int.class), entity, 10, 20));
        assertEquals(6.0, invoker.invoke3(localIndex(TestMethodEntity.class, "addThreeDoubles", double.class, double.class, double.class), entity, 1.0, 2.0, 3.0));
        assertEquals(10, invoker.invoke4(localIndex(TestMethodEntity.class, "addFourInts", int.class, int.class, int.class, int.class), entity, 1, 2, 3, 4));
        assertEquals(15, invoker.invoke5(localIndex(TestMethodEntity.class, "addFiveInts", int.class, int.class, int.class, int.class, int.class), entity, 1, 2, 3, 4, 5));
    }

    /**
     * FT-036：超过 5 参的方法使用通用 invoke。
     */
    @Test
    void ft036MoreThanFiveArguments() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        Class<?>[] types = {byte.class, short.class, int.class, long.class, float.class, double.class, boolean.class, char.class};
        assertNull(invoker.invoke(localIndex(TestMethodEntity.class, "setAllPrimitives", types), entity,
                (byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A'));
        assertEquals((byte) 1, invoker.byteInvoke(localIndex(TestMethodEntity.class, "getByte"), entity));
        assertEquals((short) 2, invoker.shortInvoke(localIndex(TestMethodEntity.class, "getShort"), entity));
        assertEquals(3, invoker.intInvoke(localIndex(TestMethodEntity.class, "getInt"), entity));
        assertEquals(4L, invoker.longInvoke(localIndex(TestMethodEntity.class, "getLong"), entity));
        assertEquals(5.0f, invoker.floatInvoke(localIndex(TestMethodEntity.class, "getFloat"), entity));
        assertEquals(6.0, invoker.doubleInvoke(localIndex(TestMethodEntity.class, "getDouble"), entity));
        assertTrue(invoker.booleanInvoke(localIndex(TestMethodEntity.class, "getBoolean"), entity));
        assertEquals('A', invoker.charInvoke(localIndex(TestMethodEntity.class, "getChar"), entity));
    }

    /**
     * FT-037：0 参方法在两种 invoke 签名下等价。
     */
    @Test
    void ft037ZeroArgInvokeSignatures() {
        TestMethodEntity entity = new TestMethodEntity();
        var invoker = invoker(TestMethodEntity.class);
        invoker.invoke1(localIndex(TestMethodEntity.class, "setInt", int.class), entity, 42);
        int index = localIndex(TestMethodEntity.class, "getInt");
        assertEquals(invoker.invoke(index, entity), invoker.invoke(index, entity, new Object[]{}));
    }
}
