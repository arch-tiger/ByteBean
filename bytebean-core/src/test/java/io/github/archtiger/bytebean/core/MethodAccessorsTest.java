package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.method.ConcreteModifierEntity;
import io.github.archtiger.bytebean.core.fixtures.method.DefaultMethodImplEntity;
import io.github.archtiger.bytebean.core.fixtures.method.Method400Entity;
import io.github.archtiger.bytebean.core.fixtures.method.Method401Entity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodParentEntity;
import io.github.archtiger.bytebean.core.fixtures.method.RouteChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SameSignatureChildEntity;
import io.github.archtiger.bytebean.core.fixtures.method.TestMethodEntity;
import io.github.archtiger.bytebean.core.support.model.Holder;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MethodAccessors} 完整功能测试（FT-001 ~ FT-013）。
 * <p>
 * 用例依据 {@code docs/core/测试用例/MethodAccessors测试用例.md}，逐条验证聚合层的
 * 工厂、缓存、索引查询、统一索引调用与不同方法规模下的等价行为。
 * 边界用例见 {@link MethodAccessorsBoundaryTest}。
 */
class MethodAccessorsTest {

    /**
     * FT-001：of() 对含可调用方法的类返回非空 Holder。
     */
    @Test
    void ft001_ofReturnsNonEmptyHolderForEntityWithMethods() {
        Holder<MethodAccessors> holder = MethodAccessors.of(TestMethodEntity.class);
        assertFalse(holder.isEmpty(), "含可调用方法的类应返回非空 Holder");
    }

    /**
     * FT-002：of() 按目标类缓存，多次取得后索引与调用结果一致。
     */
    @Test
    void ft002_ofCachesByTargetClass() {
        Holder<MethodAccessors> first = MethodAccessors.of(TestMethodEntity.class);
        Holder<MethodAccessors> second = MethodAccessors.of(TestMethodEntity.class);
        assertFalse(first.isEmpty());
        assertFalse(second.isEmpty());

        MethodAccessors firstAccessors = Objects.requireNonNull(first.value());
        MethodAccessors secondAccessors = Objects.requireNonNull(second.value());
        TestMethodEntity entity = new TestMethodEntity();
        int index = firstAccessors.getMethodIndexByNameAndParamTypes("add", int.class, int.class);
        assertEquals(index, secondAccessors.getMethodIndexByNameAndParamTypes("add", int.class, int.class));
        assertEquals(3, secondAccessors.invoke2(index, entity, 1, 2));
        assertEquals(3, firstAccessors.invoke2(index, entity, 1, 2));
    }

    /**
     * FT-003：getMethodIndexByNameAndParamTypes(String, Class...) 按参数类型精确匹配。
     */
    @Test
    void ft003_getMethodIndexByNameAndParamTypesMatches() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());
        assertTrue(accessors.getMethodIndexByNameAndParamTypes("add", int.class, int.class) >= 0);
    }

    /**
     * FT-004：getMethodIndexByNameAndParamTypes(String, Class...) 对不存在的方法返回 -1。
     */
    @Test
    void ft004_getMethodIndexByNameAndParamTypesReturnsMinusOneForUnmatchedParamTypes() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());
        assertEquals(-1, accessors.getMethodIndexByNameAndParamTypes("add", Integer.class, Integer.class));
    }

    /**
     * FT-005：getMethodIndexByMethod(Method) 与按名称查询命中同一索引。
     */
    @Test
    void ft005_getMethodIndexByReflectMethodMatchesNameQuery() throws Exception {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());

        Method method = TestMethodEntity.class.getMethod("getInt");
        int byMethod = accessors.getMethodIndexByMethod(method);
        assertTrue(byMethod >= 0);
        assertEquals(accessors.getMethodIndexByNameAndParamTypes("getInt"), byMethod);
    }

    /**
     * FT-006：统一索引调用子类 public 方法。
     */
    @Test
    void ft006_invokeChildPublicMethodViaUnifiedIndex() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(RouteChildEntity.class).value());
        int index = accessors.getMethodIndexByNameAndParamTypes("childPublic");
        assertEquals("child-public", accessors.invoke(index, new RouteChildEntity()));
    }

    /**
     * FT-007：统一索引调用父类 private / protected 方法。
     */
    @Test
    void ft007_invokeParentPrivateAndProtectedMethodsViaUnifiedIndex() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(RouteChildEntity.class).value());
        RouteChildEntity entity = new RouteChildEntity();

        assertEquals("parent-private", accessors.invoke(accessors.getMethodIndexByNameAndParamTypes("parentPrivate"), entity));
        assertEquals("parent-protected", accessors.invoke(accessors.getMethodIndexByNameAndParamTypes("parentProtected"), entity));
    }

    /**
     * FT-008：统一索引调用接口 default 方法。
     */
    @Test
    void ft008_invokeInterfaceDefaultMethodViaUnifiedIndex() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(DefaultMethodImplEntity.class).value());
        int index = accessors.getMethodIndexByNameAndParamTypes("defaultMethod");
        assertTrue(index >= 0, "接口 default 方法应进入索引");
        assertEquals("default-method", accessors.invoke(index, new DefaultMethodImplEntity()));
    }

    /**
     * FT-009：invoke1 特化入口经统一索引写入后可读回。
     */
    @Test
    void ft009_invoke1SpecializedApiViaUnifiedIndex() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(TestMethodEntity.class).value());
        TestMethodEntity entity = new TestMethodEntity();

        int setIndex = accessors.getMethodIndexByNameAndParamTypes("setInt", int.class);
        accessors.invoke1(setIndex, entity, 11);
        int getIndex = accessors.getMethodIndexByNameAndParamTypes("getInt");
        assertEquals(11, accessors.invoke(getIndex, entity));
    }

    /**
     * FT-010：方法数 400 / 401 两档规模下调用结果一致。
     */
    @Test
    void ft010_differentMethodScalesProduceSameResults() throws Exception {
        Class<?> atCount = Method400Entity.class;
        Class<?> overCount = Method401Entity.class;

        Holder<MethodAccessors> atHolder = MethodAccessors.of(atCount);
        Holder<MethodAccessors> overHolder = MethodAccessors.of(overCount);
        assertFalse(atHolder.isEmpty());
        assertFalse(overHolder.isEmpty());

        verifyFirstAndLastMethod(Objects.requireNonNull(atHolder.value()), atCount, 400);
        verifyFirstAndLastMethod(Objects.requireNonNull(overHolder.value()), overCount, 401);
    }

    /**
     * FT-011：同签名方法当前类优先，替换父类定义。
     */
    @Test
    void ft011_sameSignatureMethodChildClassTakesPriority() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(SameSignatureChildEntity.class).value());
        SameSignatureChildEntity entity = new SameSignatureChildEntity();

        assertEquals("child-parentPublic",
                accessors.invoke(accessors.getMethodIndexByNameAndParamTypes("parentPublic"), entity));
        assertEquals("child-parentProtected",
                accessors.invoke(accessors.getMethodIndexByNameAndParamTypes("parentProtected"), entity));
        assertEquals("child-parentDefault",
                accessors.invoke(accessors.getMethodIndexByNameAndParamTypes("parentDefault"), entity));
        assertEquals("child-parentPrivate",
                accessors.invoke(accessors.getMethodIndexByNameAndParamTypes("parentPrivate"), entity));
    }

    /**
     * FT-012：final / abstract / native 方法均进入索引，可按直接调用语义调用。
     */
    @Test
    void ft012_finalAbstractAndNativeMethodsAreIndexed() {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(ConcreteModifierEntity.class).value());
        ConcreteModifierEntity entity = new ConcreteModifierEntity();

        int finalIndex = accessors.getMethodIndexByNameAndParamTypes("finalMethod");
        int abstractIndex = accessors.getMethodIndexByNameAndParamTypes("abstractMethod");
        int nativeIndex = accessors.getMethodIndexByNameAndParamTypes("nativeMethod");
        assertTrue(finalIndex >= 0 && abstractIndex >= 0 && nativeIndex >= 0);

        assertEquals("final", accessors.invoke(finalIndex, entity));
        assertEquals("concrete-abstract", accessors.invoke(abstractIndex, entity));
    }

    /**
     * FT-013：按反射方法对象精确匹配，被覆写的父类方法对象不命中。
     */
    @Test
    void ft013_getMethodIndexByReflectMethodMatchesExactly() throws Exception {
        MethodAccessors accessors = Objects.requireNonNull(MethodAccessors.of(SameSignatureChildEntity.class).value());
        Method childMethod = SameSignatureChildEntity.class.getDeclaredMethod("parentPublic");
        Method parentMethod = MethodParentEntity.class.getDeclaredMethod("parentPublic");
        int byName = accessors.getMethodIndexByNameAndParamTypes("parentPublic");
        assertTrue(byName >= 0);
        assertEquals(byName, accessors.getMethodIndexByMethod(childMethod));
        assertEquals(-1, accessors.getMethodIndexByMethod(parentMethod));
    }

    /**
     * 对静态夹具首末方法各调用一次，验证方法清单覆盖完整规模区间。
     *
     * @param accessors   静态夹具对应的聚合访问器
     * @param entityClass 静态夹具类型
     * @param methodCount 静态夹具方法数
     * @throws Exception 静态夹具实例化失败时抛出
     */
    private static void verifyFirstAndLastMethod(MethodAccessors accessors, Class<?> entityClass,
                                                 int methodCount) throws Exception {
        Object entity = entityClass.getDeclaredConstructor().newInstance();
        assertEquals("v0", accessors.invoke(accessors.getMethodIndexByNameAndParamTypes("method0"), entity));
        assertEquals("v" + (methodCount - 1),
                accessors.invoke(accessors.getMethodIndexByNameAndParamTypes("method" + (methodCount - 1)), entity));
    }
}
