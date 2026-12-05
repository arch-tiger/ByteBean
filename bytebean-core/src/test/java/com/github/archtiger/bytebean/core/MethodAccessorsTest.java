package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.method.DefaultMethodImplEntity;
import com.github.archtiger.bytebean.core.fixtures.method.DynamicMethodFixtureFactory;
import com.github.archtiger.bytebean.core.fixtures.method.RouteChildEntity;
import com.github.archtiger.bytebean.core.fixtures.method.RouteParentEntity;
import com.github.archtiger.bytebean.core.fixtures.method.SameSignatureChildEntity;
import com.github.archtiger.bytebean.core.fixtures.method.TestMethodEntity;
import com.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import com.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MethodAccessors} 聚合层完整功能测试（FT-001 ~ FT-011）。
 * <p>
 * 依据 {@code ../../../../docs/core/测试用例/MethodAccessors测试用例.md}，本文件承载聚合层自身职责：
 * 工厂创建、缓存、索引查询（两种入口）、统一索引路由（继承链 + 接口 default + 同签名替换）、
 * invoke1 特化 API。
 * <p>
 * 基础 {@link com.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker} /
 * {@link com.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker} 的完整功能测试
 * 由 {@code MethodByteCodeInvokerTest} / {@code MethodHandleInvokerTest} 承载。
 */
class MethodAccessorsTest {

    // ==================== FT-001 ~ FT-002：工厂创建与缓存 ====================

    /**
     * FT-001：of() 对含可调用方法的类返回非 null。
     */
    @Test
    void ft001_ofReturnsNonNullForEntityWithMethods() {
        MethodAccessors accessors = MethodAccessors.of(TestMethodEntity.class);
        assertNotNull(accessors, "含可调用方法的类应返回非 null 访问器");
    }

    /**
     * FT-002：of() 按目标类缓存（同一 Class 两次 of 返回同一实例）。
     */
    @Test
    void ft002_ofCachesByTargetClass() {
        MethodAccessors first = MethodAccessors.of(TestMethodEntity.class);
        MethodAccessors second = MethodAccessors.of(TestMethodEntity.class);
        assertNotNull(first);
        assertSame(first, second, "同一目标类应命中缓存返回同一实例");
    }

    // ==================== FT-003 ~ FT-005：索引查询 ====================

    /**
     * FT-003：getMethodIndex(String, Class...) 精确匹配。
     */
    @Test
    void ft003_getMethodIndexByNameAndParamTypesMatches() {
        MethodAccessors accessors = MethodAccessors.of(TestMethodEntity.class);

        // 精确匹配 int.class, int.class
        int addIndex = accessors.getMethodIndex("getInt");
        assertTrue(addIndex >= 0, "存在的方法应返回有效索引");

        // 参数类型包装不匹配 → -1
        assertEquals(-1, accessors.getMethodIndex("getInt", Integer.class),
                "包装类型不匹配应返回 -1");
    }

    /**
     * FT-004：getMethodIndex 对不存在方法返回 -1。
     */
    @Test
    void ft004_getMethodIndexReturnsMinusOneForMissing() {
        MethodAccessors accessors = MethodAccessors.of(TestMethodEntity.class);
        assertEquals(-1, accessors.getMethodIndex("definitelyNotExistMethodXYZ"),
                "不存在的方法名应返回 -1");
    }

    /**
     * FT-005：getMethodIndex(Method) 通过反射 Method 对象查索引。
     */
    @Test
    void ft005_getMethodIndexByReflectMethodWorks() throws Exception {
        MethodAccessors accessors = MethodAccessors.of(TestMethodEntity.class);

        Method method = TestMethodEntity.class.getMethod("getInt");
        int byMethod = accessors.getMethodIndex(method);
        int byString = accessors.getMethodIndex("getInt");

        assertTrue(byMethod >= 0);
        assertEquals(byString, byMethod, "反射方法查询应与字符串查询命中同一索引");
    }

    // ==================== FT-006 ~ FT-009：统一索引路由 ====================

    /**
     * FT-006：统一索引调用子类 public 方法。
     */
    @Test
    void ft006_invokeChildPublicMethodViaUnifiedIndex() {
        MethodAccessors accessors = MethodAccessors.of(RouteChildEntity.class);
        int childIndex = accessors.getMethodIndex("childPublic");

        assertEquals("child-public",
                accessors.invoke(childIndex, new RouteChildEntity()),
                "子类 public 方法应能经统一索引正常调用");
    }

    /**
     * FT-007：统一索引调用父类 private / protected 方法（按声明类路由）。
     * <p>
     * RouteChildEntity extends RouteParentEntity，父类声明 parentPrivate()（private）和 parentProtected()（protected）。
     * 聚合层需正确将统一索引转换为父类基础 invoker 的局部索引再转发。
     */
    @Test
    void ft007_invokeParentPrivateAndProtectedMethodsViaDeclarationClassRouting() {
        MethodAccessors accessors = MethodAccessors.of(RouteChildEntity.class);
        RouteChildEntity entity = new RouteChildEntity();

        // 父类 private 方法 —— 核心验证点：路由到父类基础 invoker
        int privateIndex = accessors.getMethodIndex("parentPrivate");
        assertEquals("parent-private", accessors.invoke(privateIndex, entity));

        // 父类 protected 方法
        int protectedIndex = accessors.getMethodIndex("parentProtected");
        assertEquals("parent-protected", accessors.invoke(protectedIndex, entity));
    }

    /**
     * FT-008：统一索引调用接口 default 方法（按接口声明类路由）。
     */
    @Test
    void ft008_invokeInterfaceDefaultMethodViaUnifiedIndex() {
        MethodAccessors accessors = MethodAccessors.of(DefaultMethodImplEntity.class);
        int index = accessors.getMethodIndex("defaultMethod");
        assertTrue(index >= 0, "接口 default 方法应进入索引");

        assertEquals("default-method",
                accessors.invoke(index, new DefaultMethodImplEntity()));
    }

    /**
     * FT-009：invoke1 特化 API 经统一索引路由正确。
     * <p>
     * MethodInvoker.invoke1(int, Object, Object) 接收 1 个参数，验证聚合层特化入口不绕过索引转换。
     */
    @Test
    void ft009_invoke1SpecializedApiRoutesCorrectly() {
        MethodAccessors accessors = MethodAccessors.of(TestMethodEntity.class);

        // 先通过 invoke1 调 setInt(int)，再通过 invoke 调 getInt() 读出结果
        int setIndex = accessors.getMethodIndex("setInt", int.class);
        accessors.invoke1(setIndex, new TestMethodEntity(), 123);

        // 读回时用新实例
        int getIndex = accessors.getMethodIndex("getInt");
        assertEquals(0, accessors.invoke(getIndex, new TestMethodEntity()),
                "不同实例的值互不影响（invoke1 写入的是前一个实例）");

        // 正确写法：在同一实例上写然后读
        TestMethodEntity entity = new TestMethodEntity();
        accessors.invoke1(setIndex, entity, 456);
        assertEquals(456, accessors.invoke(getIndex, entity));
    }

    // ==================== FT-010：方法体积预算评分边界 ====================

    /**
     * FT-010：方法数 400 / 401 且无参时，体积预算评分均在安全区内，不触发降级。
     * <p>
     * 动态工厂生成的是无参方法，400 方法 × ΣK=0 的 score ≈ 0.075，
     * 401 方法 × ΣK=0 的 score ≈ 0.076，均远低于预算 1.0，
     * 两侧都走 ByteCode 路径。降级触发条件为「方法数 × 平均每方法参数数」
     * 乘积推高 score 至 1.0 以上（如 400 方法 × 平均 14 参数 → score ≈ 1.025）。
     */
    @Test
    void ft010_methodBudgetScoreBoth400And401SelectByteCode() throws Exception {
        final Class<?> atCount = DynamicMethodFixtureFactory.methodEntity(400);
        final Class<?> overCount = DynamicMethodFixtureFactory.methodEntity(401);

        // 无参方法的 score 计算：
        // methodByteCodeBudgetScore(N, 0) = (53 + 11N) / 58981
        double score400 = ByteCodeBudgetScore.methodByteCodeBudgetScore(400, 0);
        double score401 = ByteCodeBudgetScore.methodByteCodeBudgetScore(401, 0);
        assertTrue(score400 <= 1.0, "400 无参方法 score=" + score400 + " 应在安全区");
        assertTrue(score401 <= 1.0, "401 无参方法 score=" + score401 + " 应在安全区");

        // 两侧均应生成 ByteCode 调用器，不再因数量差异触发降级
        assertNotNull(MethodByteCodeInvoker.of(atCount), "400 方法应生成字节码调用器");
        assertNotNull(MethodByteCodeInvoker.of(overCount), "401 方法（无参）也应生成字节码调用器");

        final MethodAccessors atAccessors = MethodAccessors.of(atCount);
        final MethodAccessors overAccessors = MethodAccessors.of(overCount);
        assertNotNull(atAccessors, "400 方法聚合层应可用");
        assertNotNull(overAccessors, "401 方法聚合层应可用");

        verifyFirstAndLastMethod(atAccessors, atCount, 400);
        verifyFirstAndLastMethod(overAccessors, overCount, 401);
    }

    /**
     * 对动态夹具的首方法与末方法各调用一次，确认统一索引覆盖完整方法区间。
     */
    private static void verifyFirstAndLastMethod(MethodAccessors accessors, Class<?> entityClass,
                                                 int methodCount) throws Exception {
        final Object entity = entityClass.getDeclaredConstructor().newInstance();
        assertEquals("v0", accessors.invoke(accessors.getMethodIndex("method0"), entity),
                "首方法应经统一索引返回固定值");
        assertEquals("v" + (methodCount - 1),
                accessors.invoke(accessors.getMethodIndex("method" + (methodCount - 1)), entity),
                "末方法应经统一索引返回固定值");
    }

    // ==================== FT-011：同签名方法当前类优先 ====================

    /**
     * FT-011：同签名方法当前类优先替换父类定义。
     * <p>
     * SameSignatureChildEntity extends MethodParentEntity，子类覆写了 parentPublic() / parentProtected() /
     * parentDefault() / parentPrivate() / parentToString() 等同签名方法。
     * 统一索引只能收录子类版本，调用必须命中子类实现。
     */
    @Test
    void ft011_sameSignatureMethodChildClassTakesPriority() {
        MethodAccessors accessors = MethodAccessors.of(SameSignatureChildEntity.class);
        SameSignatureChildEntity entity = new SameSignatureChildEntity();

        int publicIndex = accessors.getMethodIndex("parentPublic");
        int protectedIndex = accessors.getMethodIndex("parentProtected");
        int defaultIndex = accessors.getMethodIndex("parentDefault");
        int privateIndex = accessors.getMethodIndex("parentPrivate");

        // 全部命中子类版本（索引空间已排除父类同签名条目）
        assertEquals("child-parentPublic", accessors.invoke(publicIndex, entity));
        assertEquals("child-parentProtected", accessors.invoke(protectedIndex, entity));
        assertEquals("child-parentDefault", accessors.invoke(defaultIndex, entity));
        assertEquals("child-parentPrivate", accessors.invoke(privateIndex, entity));
    }
}
