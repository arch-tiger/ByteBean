package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.constructor.ConstructorOverThresholdEntity;
import com.github.archtiger.bytebean.core.fixtures.constructor.ConstructorVisibilityEntity;
import com.github.archtiger.bytebean.core.fixtures.constructor.TestConstructorEntity;
import com.github.archtiger.bytebean.core.fixtures.resolver.ResolverAbstractEntity;
import com.github.archtiger.bytebean.core.fixtures.resolver.ResolverEnumFixture;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ConstructorAccessors} 聚合层测试。
 * <p>
 * 依据 {@code docs/测试用例/ConstructorInvoker测试用例.md}：
 * 承载类级硬约束拒绝（FT-017 ~ FT-018）、策略选择 / 缓存 / 聚合层查询
 * （FT-025 ~ FT-028）与聚合层边界（EB-029 ~ EB-034），
 * 这些用例只归属聚合层、不写入两条实现路径的镜像文件（用例文档 0.5 归属表）。
 * <p>
 * 构造器不继承（公共约定 2），聚合层索引空间即目标类声明类局部索引；
 * 两条基础路径的等价性由镜像文件逐条承载，本文件 FT-026 只做跨路径实例一致性对照。
 */
class ConstructorAccessorsTest {

    // ==================== 工具方法 ====================

    /**
     * 读取聚合层实例当前选中的底层 invoker。
     * <p>
     * {@link ConstructorAccessors} 未公开底层策略字段，而 FT-027 / FT-028 的
     * 文档预期明确要求观察「底层 invoker 为哪条路径」，此处经反射读取私有字段实现，
     * 属用例文档规定的观察点，不额外断言其他实现细节。
     *
     * @param accessors 聚合层实例
     * @return 底层 invoker
     */
    private static ConstructorInvoker underlyingInvokerOf(ConstructorAccessors accessors) {
        try {
            Field field = ConstructorAccessors.class.getDeclaredField("constructorInvoker");
            field.setAccessible(true);
            return (ConstructorInvoker) field.get(accessors);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("读取底层 invoker 字段失败", e);
        }
    }

    // ==================== 3.6 类级硬约束拒绝（FT-017 ~ FT-018） ====================

    /**
     * FT-017：{@code abstract} 类构造器不可用，{@code of} 在解析阶段抛 IllegalArgumentException
     * 且透明传播（不返回访问器、不产生半初始化状态）。
     * <p>
     * 依据：README「硬约束 · abstract」行（与 ByteBeanMemberResolver 测试用例 EB-003 同源，
     * 本条只验证 of 的透明传播）。
     */
    @Test
    void ft017_abstractClassRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverAbstractEntity.class),
                "abstract 类应在解析阶段被拒绝");
    }

    /**
     * FT-018：{@code enum} 构造器不可用，{@code of} 在解析阶段抛 IllegalArgumentException。
     * <p>
     * 依据：README「硬约束 · enum」行（JVM 禁止经构造器创建枚举实例）。
     */
    @Test
    void ft018_enumClassRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverEnumFixture.class),
                "enum 类应在解析阶段被拒绝");
    }

    // ==================== 3.9 策略选择与缓存（FT-025 ~ FT-028） ====================

    /**
     * FT-025：工厂按目标类缓存，连续两次 {@code of} 返回同一实例（{@code ==}）。
     * <p>
     * 依据：README·架构缓存机制（Caffeine 弱引用缓存，按目标 Class 索引）。
     */
    @Test
    void ft025_accessorsCachedPerTargetClass() {
        ConstructorAccessors first = ConstructorAccessors.of(TestConstructorEntity.class);
        ConstructorAccessors second = ConstructorAccessors.of(TestConstructorEntity.class);
        assertNotNull(first);
        assertNotNull(second);
        assertSame(first, second, "同一目标类应命中缓存返回同一实例");
    }

    /**
     * FT-026：两条策略路径（字节码 / MethodHandle）实例化同一批构造器，
     * 构造出的实例字段完全一致。
     * <p>
     * 依据：README·架构统一索引空间（两条路径共享同一份声明类索引空间，调用结果必须一致）。
     */
    @Test
    void ft026_bothStrategyPathsProduceEquivalentInstances() {
        Class<?> targetClass = TestConstructorEntity.class;
        ConstructorAccessors accessors = ConstructorAccessors.of(targetClass);
        ConstructorByteCodeInvoker byteCodeInvoker = ConstructorByteCodeInvoker.of(targetClass);
        ConstructorHandleInvoker handleInvoker = ConstructorHandleInvoker.of(targetClass);
        assertNotNull(byteCodeInvoker, "字节码路径应可构建");
        assertNotNull(handleInvoker, "Handle 路径应可构建");

        // 逐一对照同一批构造器（单参、多参、8 参、引用类型）在两条路径下的实例字段
        int intIndex = accessors.getConstructorIndex(int.class);
        TestConstructorEntity byByteCode = (TestConstructorEntity) byteCodeInvoker.newInstance(intIndex, 42);
        TestConstructorEntity byHandle = (TestConstructorEntity) handleInvoker.newInstance(intIndex, 42);
        assertEquals(byByteCode.getIntValue(), byHandle.getIntValue(), "int 构造器实例应一致");
        assertEquals(42, byHandle.getIntValue());

        int twoArgIndex = accessors.getConstructorIndex(int.class, long.class);
        TestConstructorEntity bcTwo = (TestConstructorEntity) byteCodeInvoker.newInstance(twoArgIndex, 1, 2L);
        TestConstructorEntity mhTwo = (TestConstructorEntity) handleInvoker.newInstance(twoArgIndex, 1, 2L);
        assertEquals(bcTwo.getIntValue(), mhTwo.getIntValue());
        assertEquals(bcTwo.getLongValue(), mhTwo.getLongValue());

        int stringIndex = accessors.getConstructorIndex(String.class);
        TestConstructorEntity bcStr = (TestConstructorEntity) byteCodeInvoker.newInstance(stringIndex, "abc");
        TestConstructorEntity mhStr = (TestConstructorEntity) handleInvoker.newInstance(stringIndex, "abc");
        assertEquals(bcStr.getStringValue(), mhStr.getStringValue(), "String 构造器实例应一致");

        int eightArgIndex = accessors.getConstructorIndex(byte.class, short.class, int.class, long.class,
                float.class, double.class, boolean.class, char.class);
        Object bcEight = byteCodeInvoker.newInstance(eightArgIndex,
                (byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A');
        Object mhEight = handleInvoker.newInstance(eightArgIndex,
                (byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A');
        assertEquals(((TestConstructorEntity) bcEight).getByteValue(),
                ((TestConstructorEntity) mhEight).getByteValue());
        assertEquals(((TestConstructorEntity) bcEight).getCharValue(),
                ((TestConstructorEntity) mhEight).getCharValue());
    }

    /**
     * FT-027：构造器数未超阈值（夹具 A，18 ≤ 20）时聚合层优先选中字节码路径。
     * <p>
     * 依据：README·架构策略选择。
     */
    @Test
    void ft027_belowThresholdPrefersByteCodePath() {
        assertTrue(TestConstructorEntity.class.getDeclaredConstructors().length <= 20,
                "夹具 A 构造器数应不超过阈值 20");
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);
        assertTrue(underlyingInvokerOf(accessors) instanceof ConstructorByteCodeInvoker,
                "未超阈值时应选中字节码路径，实际 " + underlyingInvokerOf(accessors).getClass().getName());
    }

    /**
     * FT-028：构造器数超阈值（夹具 F，21 > 20）时聚合层回退 MethodHandle 路径，调用正常。
     * <p>
     * 依据：README·架构自动回退（构造器阈值 20）。
     */
    @Test
    void ft028_overThresholdFallsBackToHandlePath() {
        assertEquals(21, ConstructorOverThresholdEntity.class.getDeclaredConstructors().length,
                "夹具 F 应声明 21 个构造器（> 阈值 20）");
        ConstructorAccessors accessors = ConstructorAccessors.of(ConstructorOverThresholdEntity.class);
        assertTrue(underlyingInvokerOf(accessors) instanceof ConstructorHandleInvoker,
                "超阈值时应回退 MethodHandle 路径，实际 " + underlyingInvokerOf(accessors).getClass().getName());

        // 回退成功后调用正常（对外行为一致）
        int intIndex = accessors.getConstructorIndex(int.class);
        Object instance = accessors.newInstance(intIndex, 42);
        assertEquals(42, ((ConstructorOverThresholdEntity) instance).getValue());
    }

    // ==================== 4.5 聚合层查询与类级边界（EB-029 ~ EB-034） ====================

    /**
     * EB-029：{@code getConstructorIndex} 参数类型数组为 {@code null} 时返回 -1，
     * 不抛 NullPointerException（Arrays.equals 对 null 与真实数组不相等）。
     * <p>
     * 依据：公共约定 3、4。
     */
    @Test
    void eb029_nullParamTypesArrayReturnsMinusOne() {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);
        int index = assertDoesNotThrow(() -> accessors.getConstructorIndex((Class<?>[]) null),
                "null 类型数组不得抛 NullPointerException");
        assertEquals(-1, index, "null 数组与任何真实参数列表都不相等，应返回 -1");
    }

    /**
     * EB-030：空参数类型数组匹配无参构造器，返回索引 0（等价于无参构造器查询）。
     * <p>
     * 依据：公共约定 1。
     */
    @Test
    void eb030_emptyParamTypesArrayMatchesNoArgsConstructor() {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);
        assertEquals(0, accessors.getConstructorIndex(new Class<?>[0]),
                "空参数数组应等价于无参构造器查询（索引 0）");
    }

    /**
     * EB-031：{@code getConstructorIndex(Constructor)} 传 {@code null} 抛 NullPointerException
     * （内部访问 constructor.getParameterTypes()）。
     * <p>
     * 依据：公共约定（类级参数快速失败）。
     */
    @Test
    void eb031_nullConstructorThrowsNpe() {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);
        assertThrows(NullPointerException.class,
                () -> accessors.getConstructorIndex((Constructor<?>) null),
                "Constructor 入参为 null 时应抛 NullPointerException");
    }

    /**
     * EB-032：primitive 与包装类型查询不等价，{@code Integer.class} 查不到 {@code (int)} 构造器。
     * <p>
     * 依据：公共约定 4（int 与 Integer 视为不同类型、各占独立索引）。
     * <p>
     * <b>文档矛盾点取舍：</b>文档预期「返回 -1」与夹具 A 同时声明 {@code (Integer)} 构造器
     * 的事实冲突（Arrays.equals 精确匹配下 {@code Integer.class} 命中该构造器，实测返回 7）。
     * 本用例按公共约定 4 的意图落地：断言 int 与 Integer 索引互不相同（不互匹配），
     * 并以不含 {@code (Integer)} 构造器的夹具 B 验证 {@code Integer.class} 查询返回 -1；
     * 该矛盾点已在用例文档附录 B 登记待修订。
     */
    @Test
    void eb032_primitiveAndWrapperQueryNotEquivalent() {
        ConstructorAccessors accessors = ConstructorAccessors.of(TestConstructorEntity.class);
        int intIndex = accessors.getConstructorIndex(int.class);
        int integerIndex = accessors.getConstructorIndex(Integer.class);
        assertTrue(intIndex >= 0, "int 构造器应有独立索引");
        assertTrue(integerIndex >= 0, "Integer 构造器应有独立索引");
        assertNotEquals(intIndex, integerIndex, "int 与 Integer 查询不得互相误匹配");

        // 夹具 B 无 (Integer) 构造器：Integer.class 查询返回 -1
        ConstructorAccessors visibilityAccessors = ConstructorAccessors.of(ConstructorVisibilityEntity.class);
        assertEquals(-1, visibilityAccessors.getConstructorIndex(Integer.class),
                "无 (Integer) 构造器的目标类上 Integer.class 查询应返回 -1");
    }

    /**
     * EB-033：{@code of} 对 abstract / enum 目标类传播 {@code ByteBeanMemberResolver}
     * 的 IllegalArgumentException（异常类型与消息一致）。
     * <p>
     * 依据：README「硬约束」两行 + 公共约定 8。
     */
    @Test
    void eb033_ofPropagatesClassLevelHardConstraint() {
        IllegalArgumentException abstractError = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverAbstractEntity.class));
        assertTrue(abstractError.getMessage().startsWith("ByteBean constructor resolver does not support target class"),
                "异常消息应与 ByteBeanMemberResolver 一致，实际：" + abstractError.getMessage());

        IllegalArgumentException enumError = assertThrows(IllegalArgumentException.class,
                () -> ConstructorAccessors.of(ResolverEnumFixture.class));
        assertTrue(enumError.getMessage().startsWith("ByteBean constructor resolver does not support target class"),
                "异常消息应与 ByteBeanMemberResolver 一致，实际：" + enumError.getMessage());
    }

    /**
     * EB-034：{@code of} 的类级参数快速失败——{@code null} 抛 NullPointerException，
     * primitive / 数组类型抛 IllegalArgumentException。
     * <p>
     * 依据：公共约定（类级参数快速失败，与 ByteBeanMemberResolver 行为同源）。
     */
    @Test
    void eb034_ofRejectsNullPrimitiveAndArrayType() {
        // null：Caffeine 缓存键非空校验快速失败
        assertThrows(NullPointerException.class, () -> ConstructorAccessors.of(null));

        // primitive：解析阶段拦截
        assertThrows(IllegalArgumentException.class, () -> ConstructorAccessors.of(int.class),
                "primitive 类型应抛 IllegalArgumentException");

        // 数组：解析阶段拦截
        assertThrows(IllegalArgumentException.class, () -> ConstructorAccessors.of(String[].class),
                "数组类型应抛 IllegalArgumentException");
    }
}
