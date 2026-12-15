package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.method.BridgeEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ConcreteModifierEntity;
import io.github.archtiger.bytebean.core.fixtures.method.DefaultMethodImplEntity;
import io.github.archtiger.bytebean.core.fixtures.method.Method400Entity;
import io.github.archtiger.bytebean.core.fixtures.method.Method401Entity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodParentEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodReturnTypeEntity;
import io.github.archtiger.bytebean.core.fixtures.method.NoMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.OverloadEntity;
import io.github.archtiger.bytebean.core.fixtures.method.RouteChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SameSignatureChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SpecialSignatureEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeepChildEntity;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.support.model.Holder;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MethodAccessors} 完整功能测试（FT-001 ~ FT-020）。
 * <p>
 * 用例依据 {@code docs/core/测试用例/MethodAccessors测试用例.md}。
 */
class MethodAccessorsTest {

    /** FT-001：of() 对含可调用方法的类返回非空 Holder。 */
    @Test
    void ft001OfReturnsNonEmptyHolder() {
        assertFalse(MethodAccessors.of(MethodEntity.class).isEmpty());
    }

    /** FT-002：重复取得访问器后索引与调用结果一致，不承诺实例相同。 */
    @Test
    void ft002RepeatedOfKeepsSemantics() {
        Holder<MethodAccessors> first = MethodAccessors.of(MethodEntity.class);
        Holder<MethodAccessors> second = MethodAccessors.of(MethodEntity.class);
        assertTrue(first.nonEmpty() && second.nonEmpty());

        MethodAccessors firstValue = Objects.requireNonNull(first.value());
        MethodAccessors secondValue = Objects.requireNonNull(second.value());
        int index = firstValue.indexOfNameAndParams("add", int.class, int.class);
        assertEquals(index, secondValue.indexOfNameAndParams("add", int.class, int.class));
        assertEquals(3, firstValue.invoke2(index, new MethodEntity(), 1, 2));
        assertEquals(3, secondValue.invoke2(index, new MethodEntity(), 1, 2));
    }

    /** FT-003：按方法名与参数类型精确查询返回有效索引。 */
    @Test
    void ft003IndexOfNameAndParamsMatches() {
        assertTrue(Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value())
                .indexOfNameAndParams("add", int.class, int.class) >= 0);
    }

    /** FT-004：参数类型按包装类型查询时不匹配，返回 -1。 */
    @Test
    void ft004IndexOfNameAndParamsRejectsWrapperTypes() {
        assertEquals(-1, Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value())
                .indexOfNameAndParams("add", Integer.class, Integer.class));
    }

    /** FT-005：按反射方法对象查询与按名查询命中同一索引。 */
    @Test
    void ft005IndexOfMethodMatchesNameQuery() throws Exception {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodReturnTypeEntity.class).value());
        Method method = MethodReturnTypeEntity.class.getMethod("getValue");
        int byMethod = accessors.indexOfMethod(method);
        assertTrue(byMethod >= 0);
        assertEquals(accessors.indexOfNameAndParams("getValue"), byMethod);
    }

    /** FT-006：统一索引调用当前类 public 方法。 */
    @Test
    void ft006InvokeCurrentClassPublicMethod() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(RouteChildEntity.class).value());
        assertEquals("child-public", accessors.invoke(
                accessors.indexOfNameAndParams("childPublic"), new RouteChildEntity()));
    }

    /** FT-007：统一索引调用父类 private / protected 方法。 */
    @Test
    void ft007InvokeParentPrivateAndProtectedMethods() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(RouteChildEntity.class).value());
        RouteChildEntity entity = new RouteChildEntity();
        assertEquals("parent-private", accessors.invoke(accessors.indexOfNameAndParams("parentPrivate"), entity));
        assertEquals("parent-protected", accessors.invoke(accessors.indexOfNameAndParams("parentProtected"), entity));
    }

    /** FT-008：统一索引调用接口默认方法。 */
    @Test
    void ft008InvokeInterfaceDefaultMethod() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(DefaultMethodImplEntity.class).value());
        assertEquals("default-method", accessors.invoke(
                accessors.indexOfNameAndParams("defaultMethod"), new DefaultMethodImplEntity()));
    }

    /** FT-009：基础类型参数与返回值特化入口经统一索引可用。 */
    @Test
    void ft009PrimitiveSpecializedEntriesViaUnifiedIndex() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodEntity.class).value());
        MethodEntity entity = new MethodEntity();
        accessors.invoke1(accessors.indexOfNameAndParams("setValue", int.class), entity, 11);
        assertEquals(11, accessors.invoke(accessors.indexOfNameAndParams("getValue"), entity));
    }

    /** FT-010：400 / 401 个方法的规模边界两侧首末方法调用结果一致。 */
    @Test
    void ft010ScaleBoundaryKeepsSemantics() throws Exception {
        verifyScale(Objects.requireNonNull(MethodAccessors.of(Method400Entity.class).value()),
                Method400Entity.class, 400);
        verifyScale(Objects.requireNonNull(MethodAccessors.of(Method401Entity.class).value()),
                Method401Entity.class, 401);
    }

    /** FT-011：父子同签名按名命中子类覆写版本。 */
    @Test
    void ft011SameSignatureChildWins() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(SameSignatureChildEntity.class).value());
        SameSignatureChildEntity entity = new SameSignatureChildEntity();
        assertEquals("child-parentPublic",
                accessors.invoke(accessors.indexOfNameAndParams("parentPublic"), entity));
        assertEquals("child-parentProtected",
                accessors.invoke(accessors.indexOfNameAndParams("parentProtected"), entity));
        assertEquals("child-parentDefault",
                accessors.invoke(accessors.indexOfNameAndParams("parentDefault"), entity));
        assertEquals("child-parentPrivate",
                accessors.invoke(accessors.indexOfNameAndParams("parentPrivate"), entity));
    }

    /** FT-012：final / abstract / native 方法均进入索引，调用语义与直接调用一致。 */
    @Test
    void ft012ModifierMethodsAreIndexed() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(ConcreteModifierEntity.class).value());
        ConcreteModifierEntity entity = new ConcreteModifierEntity();
        int finalIndex = accessors.indexOfNameAndParams("finalMethod");
        int abstractIndex = accessors.indexOfNameAndParams("abstractMethod");
        int nativeIndex = accessors.indexOfNameAndParams("nativeMethod");
        assertTrue(finalIndex >= 0 && abstractIndex >= 0 && nativeIndex >= 0);
        assertEquals("final", accessors.invoke(finalIndex, entity));
        assertEquals("concrete-abstract", accessors.invoke(abstractIndex, entity));
    }

    /** FT-013：父子同签名方法对象分别命中不同索引。 */
    @Test
    void ft013IndexOfMethodMatchesExactly() throws Exception {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(SameSignatureChildEntity.class).value());
        Method childMethod = SameSignatureChildEntity.class.getDeclaredMethod("parentPublic");
        Method parentMethod = MethodParentEntity.class.getDeclaredMethod("parentPublic");
        int childIndex = accessors.indexOfMethod(childMethod);
        int parentIndex = accessors.indexOfMethod(parentMethod);
        assertTrue(childIndex >= 0 && parentIndex >= 0);
        assertNotEquals(childIndex, parentIndex);
        assertEquals(accessors.indexOfNameAndParams("parentPublic"), childIndex);
    }

    /** FT-014：桥接方法与真实方法各占索引，均可调用。 */
    @Test
    void ft014BridgeAndRealMethodsAreIndexed() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(BridgeEntity.class).value());
        int bridgeIndex = accessors.indexOfNameAndParams("apply", Object.class);
        int realIndex = accessors.indexOfNameAndParams("apply", String.class);
        assertTrue(bridgeIndex >= 0 && realIndex >= 0);
        assertNotEquals(bridgeIndex, realIndex);
        assertEquals(4, accessors.invoke(bridgeIndex, new BridgeEntity(), (Object) "abcd"));
        assertEquals(4, accessors.invoke(realIndex, new BridgeEntity(), "abcd"));
    }

    /** FT-015：字节码创建失败时回退后 API 不变，最终创建失败返回空 Holder。 */
    @Test
    void ft015FallbackKeepsApiUnchanged() {
        assertNull(MethodByteCodeInvoker.of(SpecialSignatureEntity.class),
                "评分超阈值的目标类应无法创建字节码 invoker");
        Holder<MethodAccessors> holder = MethodAccessors.of(SpecialSignatureEntity.class);
        assertTrue(holder.nonEmpty());
        MethodAccessors accessors = Objects.requireNonNull(holder.value());
        int index = accessors.indexOfNameAndParams("m000");
        assertTrue(index >= 0);
        assertEquals("v0", accessors.invoke(index, new SpecialSignatureEntity()));
        assertTrue(MethodAccessors.of(NoMethodEntity.class).isEmpty());
    }

    /** FT-016：名参与返回类型共同约束查询，不符返回 -1。 */
    @Test
    void ft016ReturnTypeConstraint() throws Exception {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(MethodReturnTypeEntity.class).value());
        assertEquals(-1, accessors.indexOfNameAndReturnType("getValue", int.class));
        assertTrue(accessors.indexOfNameAndReturnType("getValue", String.class) >= 0);
        Method method = MethodReturnTypeEntity.class.getMethod("getValue");
        assertEquals(accessors.indexOfNameAndReturnType("getValue", String.class), accessors.indexOfMethod(method));
    }

    /**
     * 验证规模夹具首末方法可按名定位并返回既定值。
     *
     * @param accessors   目标类的聚合访问器
     * @param entityClass 目标类
     * @param methodCount 方法数
     * @throws Exception 夹具实例化失败时抛出
     */
    private static void verifyScale(MethodAccessors accessors, Class<?> entityClass, int methodCount) throws Exception {
        Object entity = entityClass.getDeclaredConstructor().newInstance();
        assertEquals("v0", accessors.invoke(accessors.indexOfNameAndParams("method0"), entity));
        assertEquals("v" + (methodCount - 1),
                accessors.invoke(accessors.indexOfNameAndParams("method" + (methodCount - 1)), entity));
    }

    /** FT-017：同名重载按参数类型精确命中，三个索引互不相同且各自返回对应结果。 */
    @Test
    void ft017OverloadsHitExactSignature() {
        MethodAccessors accessors = accessors(OverloadEntity.class);
        int intIndex = accessors.indexOfNameAndParams("process", int.class);
        int stringIndex = accessors.indexOfNameAndParams("process", String.class);
        int twoArgIndex = accessors.indexOfNameAndParams("process", int.class, String.class);

        assertTrue(intIndex >= 0 && stringIndex >= 0 && twoArgIndex >= 0);
        assertEquals(3, java.util.Set.of(intIndex, stringIndex, twoArgIndex).size(), "三个重载应各占一个索引");
        assertEquals("int:1", accessors.invoke(intIndex, new OverloadEntity(), 1));
        assertEquals("string:x", accessors.invoke(stringIndex, new OverloadEntity(), "x"));
        assertEquals("int-string:1x", accessors.invoke(twoArgIndex, new OverloadEntity(), 1, "x"));
        assertEquals(-1, accessors.indexOfNameAndParams("process", int.class, int.class));
    }

    /** FT-018：三层同签名方法按名命中最新声明，三个方法对象各得独立索引。 */
    @Test
    void ft018DeepOverrideHitsNewestDeclaration() {
        MethodAccessors accessors = accessors(ResolverDeepChildEntity.class);
        Class<?> child = ResolverDeepChildEntity.class;
        Class<?> middle = child.getSuperclass();
        Class<?> top = middle.getSuperclass();

        int byName = accessors.indexOfNameAndParams("getValue");
        int childIndex = accessors.indexOfMethod(method(child, "getValue"));
        int middleIndex = accessors.indexOfMethod(method(middle, "getValue"));
        int topIndex = accessors.indexOfMethod(method(top, "getValue"));

        assertTrue(byName >= 0 && childIndex >= 0 && middleIndex >= 0 && topIndex >= 0);
        assertEquals(byName, childIndex, "按名应命中最新声明");
        assertEquals(3, java.util.Set.of(childIndex, middleIndex, topIndex).size(), "三层声明应各占一个索引");
        assertEquals("deep-child", accessors.invoke(byName, new ResolverDeepChildEntity()));
    }

    /** FT-019：按名查询命中统一索引中首个同名重载，未命中返回 -1。 */
    @Test
    void ft019IndexOfNameHitsFirstOverload() {
        MethodAccessors accessors = accessors(OverloadEntity.class);

        int byName = accessors.indexOfName("process");
        int bySignature = accessors.indexOfNameAndParams("process", int.class);
        int otherSignature = accessors.indexOfNameAndParams("process", int.class, String.class);

        assertTrue(byName >= 0 && bySignature >= 0 && otherSignature >= 0);
        assertTrue(byName <= bySignature && byName <= otherSignature, "按名应命中统一索引最小的同名重载");
        assertEquals("process", accessors.memberNameOf(byName));
        assertEquals(-1, accessors.indexOfName("absent"));
    }

    /** FT-020：反查方法名与按名查询互逆，不改变索引空间。 */
    @Test
    void ft020MemberNameOfInvertsIndexOfName() {
        MethodAccessors accessors = accessors(ResolverDeepChildEntity.class);
        Class<?> child = ResolverDeepChildEntity.class;
        int childIndex = accessors.indexOfMethod(method(child, "getValue"));

        assertEquals("getValue", accessors.memberNameOf(childIndex));
        assertTrue(accessors.indexOfName(accessors.memberNameOf(childIndex)) <= childIndex,
                "同名多声明时按名只能命中首个索引");

        MethodAccessors overloads = accessors(OverloadEntity.class);
        int firstOverload = overloads.indexOfName("process");
        assertEquals("process", overloads.memberNameOf(firstOverload));
        assertEquals(firstOverload, overloads.indexOfName(overloads.memberNameOf(firstOverload)));
    }

    /** 反射取声明类自身声明的无参方法。 */
    private static Method method(Class<?> declaringClass, String name) {
        try {
            return declaringClass.getDeclaredMethod(name);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 取得目标类的非空聚合访问器。 */
    private static MethodAccessors accessors(Class<?> targetClass) {
        Holder<MethodAccessors> holder = MethodAccessors.of(targetClass);
        assertFalse(holder.isEmpty(), "目标类应可定位方法: " + targetClass.getName());
        return Objects.requireNonNull(holder.value());
    }
}
