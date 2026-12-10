package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.fixtures.constructor.*;
import io.github.archtiger.bytebean.core.fixtures.constructor.*;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.fixtures.entity.Constructor100Entity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverPrivateConstructorOnlyEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 构造器访问器完整功能测试的抽象基类（镜像测试共用）。
 * <p>
 * 依据 {@code docs/core/测试用例/ConstructorInvoker测试用例.md} 第一部分（用例编号 {@code FT-xxx}），
 * 本基类承载 {@code FT-001 ~ FT-016}、{@code FT-019 ~ FT-024}、{@code FT-029}，
 * 由字节码路径与 MethodHandle 路径的镜像文件共同继承；同一用例编号在两条路径各执行一次。
 * {@code FT-017 ~ FT-018}、{@code FT-025 ~ FT-028} 属聚合层职责，不落入本基类。
 * <p>
 * 索引分层：构造器不继承（公共约定 2），聚合层 {@link ConstructorAccessors}
 * 的索引空间即目标类声明类局部索引，基础 invoker 直接消费同一索引。
 * <p>
 * 极端边界用例见 {@code AbstractConstructorInvokerBoundaryTest}。
 */
abstract class AbstractConstructorInvokerTest {

    /**
     * 被测基础 invoker（夹具 A：TestConstructorEntity，两路径均可构建）。
     */
    private ConstructorInvoker invoker;

    /**
     * 每个用例前经本路径的基础实现类构建夹具 A 的 invoker。
     * <p>
     * 公共约定 6：镜像测试直接调用基础实现类，不受工厂阈值限制；
     * 夹具 A 构造器数 18 ≤ 20，两条路径均可直接构建。
     */
    @BeforeEach
    void setUp() {
        invoker = invokerFor(TestConstructorEntity.class);
        assertNotNull(invoker, "夹具 A 的基础 invoker 应构建成功");
    }

    // ==================== 钩子与工具方法 ====================

    /**
     * 构建本路径的基础 invoker，供镜像用例直接调用基础实现。
     *
     * @param targetClass 目标类
     * @return 本路径基础 invoker；字节码路径生成失败时为 null
     */
    protected abstract ConstructorInvoker invokerFor(Class<?> targetClass);

    /**
     * 经聚合层查询目标类指定参数类型列表的构造器索引。
     * <p>
     * 依据用例文档 0.5：镜像测试的查询用例统一经 {@link ConstructorAccessors}；
     * 由于构造器不继承，该索引即基础 invoker 的声明类局部索引。
     * <p>
     * 目标类构造器全部被排除时，聚合层返回空 Holder；此时不存在可查询的访问器，
     * 索引查询按落空口径返回 -1。
     *
     * @param targetClass 目标类
     * @param paramTypes  构造器参数类型列表（含顺序）
     * @return 构造器索引；不存在精确匹配或索引空间为空时为 -1
     */
    private static int constructorIndexOf(Class<?> targetClass, Class<?>... paramTypes) {
        Holder<ConstructorAccessors> holder = ConstructorAccessors.of(targetClass);
        if (holder.isEmpty()) {
            return -1;
        }
        ConstructorAccessors accessors = Objects.requireNonNull(holder.value());
        return accessors.getConstructorIndexByParamTypes(paramTypes);
    }

    /**
     * 构建夹具 A 指定构造器的实例并断言实例化成功，返回实例。
     *
     * @param index 夹具 A 构造器索引
     * @param args  构造器参数
     * @return 夹具 A 实例
     */
    private TestConstructorEntity newTestEntity(int index, Object... args) {
        Object instance = assertDoesNotThrow(() -> invoker.newInstance(index, args),
                "夹具 A 构造器实例化应成功，index=" + index);
        return (TestConstructorEntity) instance;
    }

    // ==================== 3.1 查询契约与索引分配（FT-001 ~ FT-005，被测层：ConstructorAccessors） ====================

    /**
     * FT-001：查询无参构造器（空参数数组）返回索引 0。
     * <p>
     * 依据：公共约定 1（先按参数数量升序再按描述符，无参构造器固定索引 0）。
     */
    @Test
    void ft001_getConstructorIndexByParamTypesForNoArgsConstructorIsZero() {
        assertEquals(0, constructorIndexOf(TestConstructorEntity.class),
                "无参构造器按参数数量升序应固定排最前（索引 0）");
    }

    /**
     * FT-002：查询存在的多参构造器 {@code (int, long)} 返回有效索引。
     * <p>
     * 依据：【公开API】查询入口。
     */
    @Test
    void ft002_getConstructorIndexByParamTypesForExistingMultiParamConstructorIsValid() {
        int index = constructorIndexOf(TestConstructorEntity.class, int.class, long.class);
        assertTrue(index >= 0, "(int, long) 构造器应返回 ≥ 0 的有效索引");
    }

    /**
     * FT-003：参数类型顺序参与精确匹配，{@code (long, int)} 与 {@code (int, long)} 不互匹配。
     * <p>
     * 依据：公共约定 4（精确匹配含顺序，Arrays.equals 语义）。
     */
    @Test
    void ft003_parameterTypeOrderParticipatesInExactMatch() {
        assertEquals(-1, constructorIndexOf(TestConstructorEntity.class, long.class, int.class),
                "参数顺序颠倒后应查询不到（精确匹配含顺序）");
    }

    /**
     * FT-004：不同参数列表各自占用两两互不相同的有效索引。
     * <p>
     * 依据：公共约定 1、4。
     */
    @Test
    void ft004_distinctParameterListsOccupyDistinctIndices() {
        List<Integer> indices = new ArrayList<>();
        indices.add(constructorIndexOf(TestConstructorEntity.class));
        indices.add(constructorIndexOf(TestConstructorEntity.class, int.class));
        indices.add(constructorIndexOf(TestConstructorEntity.class, long.class));
        indices.add(constructorIndexOf(TestConstructorEntity.class, String.class));
        indices.add(constructorIndexOf(TestConstructorEntity.class, int.class, long.class));
        indices.add(constructorIndexOf(TestConstructorEntity.class, int.class, String.class));

        for (int index : indices) {
            assertTrue(index >= 0, "各参数列表应返回有效索引，实际 " + index);
        }
        // 两两互不相同：集合去重后大小不变
        Set<Integer> distinct = new HashSet<>(indices);
        assertEquals(indices.size(), distinct.size(), "不同参数列表应占用互不相同的索引");
    }

    /**
     * FT-005：查询不存在的参数类型（Runnable）返回 -1，不抛异常。
     * <p>
     * 依据：公共约定 3（查询不到返回 -1，由调用方处理）。
     */
    @Test
    void ft005_unknownParameterTypeReturnsMinusOne() {
        assertEquals(-1, constructorIndexOf(TestConstructorEntity.class, Runnable.class),
                "不存在的参数类型应返回 -1 而非抛异常");
    }

    // ==================== 3.2 当前类全部权限构造器（FT-006 ~ FT-009） ====================

    /**
     * FT-006：{@code public} 构造器可索引、可创建，标记字段为传入值。
     * <p>
     * 依据：【成员访问范围·构造器】当前类全部权限。
     */
    @Test
    void ft006_publicConstructorIndexableAndCreatable() {
        int index = constructorIndexOf(ConstructorVisibilityEntity.class, int.class);
        assertTrue(index >= 0, "public 构造器应可索引");

        ConstructorInvoker visibilityInvoker = invokerFor(ConstructorVisibilityEntity.class);
        Object instance = visibilityInvoker.newInstance(index, 1);
        ConstructorVisibilityEntity entity = (ConstructorVisibilityEntity) instance;
        assertEquals("public", entity.getVisibilityMarker(), "public 构造器应被调用");
        assertEquals(1, entity.getMarkerValue(), "标记字段应为传入值");
    }

    /**
     * FT-007：{@code protected} 构造器可索引、可创建，标记字段为传入值。
     * <p>
     * 依据：【成员访问范围·构造器】当前类全部权限。
     */
    @Test
    void ft007_protectedConstructorIndexableAndCreatable() {
        int index = constructorIndexOf(ConstructorVisibilityEntity.class, long.class);
        assertTrue(index >= 0, "protected 构造器应可索引");

        ConstructorInvoker visibilityInvoker = invokerFor(ConstructorVisibilityEntity.class);
        Object instance = visibilityInvoker.newInstance(index, 2L);
        ConstructorVisibilityEntity entity = (ConstructorVisibilityEntity) instance;
        assertEquals("protected", entity.getVisibilityMarker(), "protected 构造器应被调用");
        assertEquals(2L, entity.getMarkerValue(), "标记字段应为传入值");
    }

    /**
     * FT-008：包私有（{@code default}）构造器可索引、可创建，标记字段为传入值。
     * <p>
     * 依据：【成员访问范围·构造器】当前类全部权限。
     */
    @Test
    void ft008_defaultConstructorIndexableAndCreatable() {
        int index = constructorIndexOf(ConstructorVisibilityEntity.class, String.class);
        assertTrue(index >= 0, "包私有构造器应可索引");

        ConstructorInvoker visibilityInvoker = invokerFor(ConstructorVisibilityEntity.class);
        Object instance = visibilityInvoker.newInstance(index, "default-marker");
        ConstructorVisibilityEntity entity = (ConstructorVisibilityEntity) instance;
        assertEquals("default", entity.getVisibilityMarker(), "包私有构造器应被调用");
        assertEquals("default-marker", entity.getMarkerValue(), "标记字段应为传入值");
    }

    /**
     * FT-009：{@code private} 构造器可索引、可创建。
     * <p>
     * 夹具 B 验证 {@code private (boolean)} 构造器，夹具 H 验证仅声明 private 无参构造器的情形。
     * <p>
     * 依据：【成员访问范围·构造器】当前类全部权限。
     */
    @Test
    void ft009_privateConstructorIndexableAndCreatable() {
        // 夹具 B：private (boolean) 构造器
        int index = constructorIndexOf(ConstructorVisibilityEntity.class, boolean.class);
        assertTrue(index >= 0, "private 构造器应可索引");

        ConstructorInvoker visibilityInvoker = invokerFor(ConstructorVisibilityEntity.class);
        Object instance = visibilityInvoker.newInstance(index, Boolean.TRUE);
        ConstructorVisibilityEntity entity = (ConstructorVisibilityEntity) instance;
        assertEquals("private", entity.getVisibilityMarker(), "private 构造器应被调用");
        assertEquals(Boolean.TRUE, entity.getMarkerValue(), "标记字段应为传入值");

        // 夹具 H：仅 private 无参构造器，索引 0 调用成功
        int privateOnlyIndex = constructorIndexOf(ResolverPrivateConstructorOnlyEntity.class);
        assertEquals(0, privateOnlyIndex, "夹具 H 仅一个 private 无参构造器，应为索引 0");

        ConstructorInvoker privateOnlyInvoker = invokerFor(ResolverPrivateConstructorOnlyEntity.class);
        Object privateOnlyInstance = privateOnlyInvoker.newInstance(privateOnlyIndex);
        assertNotNull(privateOnlyInstance, "仅 private 无参构造器的类应可实例化");
        assertTrue(privateOnlyInstance instanceof ResolverPrivateConstructorOnlyEntity);
    }

    // ==================== 3.3 varargs 与 synthetic 构造器（FT-010 ~ FT-012） ====================

    /**
     * FT-010：varargs 构造器按数组类型整体匹配，不展开为多个参数。
     * <p>
     * 依据：【成员访问范围·构造器】当前类 varargs。
     */
    @Test
    void ft010_varargsConstructorMatchedByArrayTypeAsWhole() {
        int varargsIndex = constructorIndexOf(ConstructorVarargsEntity.class, String[].class);
        assertTrue(varargsIndex >= 0, "varargs 构造器应按 String[] 数组类型整体匹配");

        // 不展开：查询 (String) 不应命中 varargs 构造器
        assertEquals(-1, constructorIndexOf(ConstructorVarargsEntity.class, String.class),
                "varargs 构造器不得展开为多个 String 参数被查询");
    }

    /**
     * FT-011：varargs 构造器传入数组实例创建成功，构造器接收到长度为 2 的数组。
     * <p>
     * 依据：【成员访问范围·构造器】当前类 varargs。
     * <p>
     * {@code String[]} 需包装为 {@code new Object[]{...}}，否则会被
     * {@code newInstance(int, Object...)} 当作外层 args 数组吞并。
     */
    @Test
    void ft011_varargsConstructorAcceptsArrayInstance() {
        int varargsIndex = constructorIndexOf(ConstructorVarargsEntity.class, String[].class);

        ConstructorInvoker varargsInvoker = invokerFor(ConstructorVarargsEntity.class);
        Object instance = varargsInvoker.newInstance(varargsIndex,
                new Object[]{new String[]{"a", "b"}});
        ConstructorVarargsEntity entity = (ConstructorVarargsEntity) instance;
        assertNotNull(entity.getValues(), "varargs 数组应按整体传入");
        assertEquals(2, entity.getValues().length, "构造器应接收到长度为 2 的数组");
        assertEquals("a", entity.getValues()[0]);
        assertEquals("b", entity.getValues()[1]);
    }

    /**
     * FT-012：非静态内部类构造器全部被排除，聚合层返回空 Holder，按首参为外部类型的参数列表查询返回 -1。
     * <p>
     * 依据：【成员访问范围·构造器】不入索引之 synthetic 构造器行。
     */
    @Test
    void ft012_innerClassSyntheticConstructorExcludedFromIndex() {
        Class<?> innerClass = ConstructorOuterEntity.ConstructorInnerEntity.class;
        assertTrue(ConstructorAccessors.of(innerClass).isEmpty(),
                "非静态内部类构造器全部被排除时应返回空 Holder");
        assertEquals(-1, constructorIndexOf(innerClass, ConstructorOuterEntity.class, int.class),
                "synthetic 构造器不应进入索引，查询返回 -1");
    }

    // ==================== 3.4 无参构造器与 newInstance()（FT-013 ~ FT-015） ====================

    /**
     * FT-013：无参构造器位于索引 0。
     * <p>
     * 依据：公共约定 1。
     */
    @Test
    void ft013_noArgsConstructorLocatedAtIndexZero() {
        assertEquals(0, constructorIndexOf(TestConstructorEntity.class),
                "无参构造器应位于索引 0");
    }

    /**
     * FT-014：无参 {@code newInstance()} 调用索引 0 构造器，返回目标类实例且字段为默认值。
     * <p>
     * 依据：【公开API】无参入口契约 + 公共约定 1。
     */
    @Test
    void ft014_newInstanceInvokesNoArgsConstructor() {
        Object instance = invoker.newInstance();
        assertNotNull(instance, "newInstance() 应返回实例");
        TestConstructorEntity entity = (TestConstructorEntity) instance;
        // 无参构造器不写入任何字段，各字段保持类型默认值
        assertEquals(0, entity.getIntValue());
        assertEquals(0L, entity.getLongValue());
        assertEquals(0.0f, entity.getFloatValue(), 0.0f);
        assertEquals(0.0, entity.getDoubleValue(), 0.0);
        assertEquals(false, entity.isBooleanValue());
        assertEquals((byte) 0, entity.getByteValue());
        assertEquals((short) 0, entity.getShortValue());
        assertEquals('\u0000', entity.getCharValue());
        assertNull(entity.getStringValue());
        assertNull(entity.getIntegerValue());
    }

    /**
     * FT-015：无无参构造器时 {@code newInstance()} 调用索引 0 构造器，该构造器需要参数则抛 IllegalArgumentException。
     * <p>
     * 依据：【公开API】无参入口契约；用例文档 FT-015 明确缺参失败的具体异常类型。
     */
    @Test
    void ft015_newInstanceWithoutNoArgsConstructorFailsOnFirstConstructor() {
        ConstructorInvoker varargsInvoker = invokerFor(ConstructorVarargsEntity.class);
        assertNotNull(varargsInvoker, "夹具 D 的基础 invoker 应构建成功");
        assertThrows(IllegalArgumentException.class, varargsInvoker::newInstance,
                "索引 0 构造器需要参数时 newInstance() 应抛 IllegalArgumentException");
    }

    // ==================== 3.5 构造器不继承（FT-016） ====================

    /**
     * FT-016：父类构造器不进子类索引，查询返回 -1；子类自身声明照常可索引。
     * <p>
     * 依据：【成员访问范围·构造器】父类构造器一律不参与。
     */
    @Test
    void ft016_parentConstructorsExcludedFromChildIndex() {
        // 父类独有构造器（int / long / boolean，含 private）在子类上查询均返回 -1
        assertEquals(-1, constructorIndexOf(ConstructorChildEntity.class, int.class),
                "父类 public (int) 构造器不应进入子类索引");
        assertEquals(-1, constructorIndexOf(ConstructorChildEntity.class, long.class),
                "父类 protected (long) 构造器不应进入子类索引");
        assertEquals(-1, constructorIndexOf(ConstructorChildEntity.class, boolean.class),
                "父类 private (boolean) 构造器不应进入子类索引");

        // 子类自身声明（与父类参数列表重名）照常可索引，不产生跨类路由
        assertTrue(constructorIndexOf(ConstructorChildEntity.class, String.class) >= 0,
                "子类自身 (String) 构造器应可索引");
    }

    // ==================== 3.7 自动拆装箱与参数传递（FT-019 ~ FT-022） ====================

    /**
     * FT-019：基本类型参数可传对应包装类型（自动拆箱），字段为拆箱后的值。
     * <p>
     * 依据：【成员访问范围·构造器】当前类全部权限 + 公共约定 7。
     */
    @Test
    void ft019_boxedValuesUnboxedForPrimitiveParameters() {
        TestConstructorEntity intEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, int.class), Integer.valueOf(100));
        assertEquals(100, intEntity.getIntValue(), "Integer 传入 int 构造器应拆箱");

        TestConstructorEntity longEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, long.class), Long.valueOf(200L));
        assertEquals(200L, longEntity.getLongValue(), "Long 传入 long 构造器应拆箱");

        TestConstructorEntity doubleEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, double.class), Double.valueOf(3.5));
        assertEquals(3.5, doubleEntity.getDoubleValue(), 0.0, "Double 传入 double 构造器应拆箱");

        TestConstructorEntity booleanEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, boolean.class), Boolean.TRUE);
        assertTrue(booleanEntity.isBooleanValue(), "Boolean 传入 boolean 构造器应拆箱");
    }

    /**
     * FT-020：引用类型参数正常传递，字段与传入值相等（含 null 值回读）。
     * <p>
     * 依据：【成员访问范围·构造器】当前类全部权限。
     */
    @Test
    void ft020_referenceTypeParametersPassedThrough() {
        TestConstructorEntity stringEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, String.class), "hello");
        assertEquals("hello", stringEntity.getStringValue(), "String 参数应原样写入字段");

        TestConstructorEntity integerEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, Integer.class), 42);
        assertEquals(42, integerEntity.getIntegerValue().intValue(), "Integer 参数应原样写入字段");
    }

    /**
     * FT-021：单参构造器全覆盖（8 个基本类型 + String，共 9 个），字段值与传入值一致。
     * <p>
     * 依据：【成员访问范围·构造器】当前类全部权限。
     */
    @Test
    void ft021_allSingleParamConstructorsPassValues() {
        TestConstructorEntity intEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, int.class), 11);
        assertEquals(11, intEntity.getIntValue());

        TestConstructorEntity longEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, long.class), 12L);
        assertEquals(12L, longEntity.getLongValue());

        TestConstructorEntity floatEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, float.class), 13.5f);
        assertEquals(13.5f, floatEntity.getFloatValue(), 0.0f);

        TestConstructorEntity doubleEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, double.class), 14.5);
        assertEquals(14.5, doubleEntity.getDoubleValue(), 0.0);

        TestConstructorEntity booleanEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, boolean.class), true);
        assertTrue(booleanEntity.isBooleanValue());

        TestConstructorEntity byteEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, byte.class), (byte) 15);
        assertEquals((byte) 15, byteEntity.getByteValue());

        TestConstructorEntity shortEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, short.class), (short) 16);
        assertEquals((short) 16, shortEntity.getShortValue());

        TestConstructorEntity charEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, char.class), 'A');
        assertEquals('A', charEntity.getCharValue());

        TestConstructorEntity stringEntity = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, String.class), "str");
        assertEquals("str", stringEntity.getStringValue());
    }

    /**
     * FT-022：多参构造器组合传递（3 参、4 参 ×2、8 参），全部字段值与传入值一致。
     * <p>
     * 依据：【成员访问范围·构造器】当前类全部权限。
     */
    @Test
    void ft022_multiParamConstructorsPassAllValues() {
        // 3 参 (int, long, double)
        TestConstructorEntity three = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, int.class, long.class, double.class),
                1, 2L, 3.0);
        assertEquals(1, three.getIntValue());
        assertEquals(2L, three.getLongValue());
        assertEquals(3.0, three.getDoubleValue(), 0.0);

        // 4 参 (byte, short, int, long)
        TestConstructorEntity fourIntegral = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, byte.class, short.class, int.class, long.class),
                (byte) 1, (short) 2, 3, 4L);
        assertEquals((byte) 1, fourIntegral.getByteValue());
        assertEquals((short) 2, fourIntegral.getShortValue());
        assertEquals(3, fourIntegral.getIntValue());
        assertEquals(4L, fourIntegral.getLongValue());

        // 4 参 (float, double, boolean, char)
        TestConstructorEntity fourMixed = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class, float.class, double.class, boolean.class, char.class),
                5.0f, 6.0, true, 'X');
        assertEquals(5.0f, fourMixed.getFloatValue(), 0.0f);
        assertEquals(6.0, fourMixed.getDoubleValue(), 0.0);
        assertTrue(fourMixed.isBooleanValue());
        assertEquals('X', fourMixed.getCharValue());

        // 8 参（全基本类型）
        TestConstructorEntity eight = newTestEntity(
                constructorIndexOf(TestConstructorEntity.class,
                        byte.class, short.class, int.class, long.class,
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

    // ==================== 3.8 参数规模（FT-023 ~ FT-024） ====================

    /**
     * FT-023：100 参数构造器实例化成功，sum 字段等于 5050。
     * <p>
     * 依据：公共约定「大参数规模可用」。
     */
    @Test
    void ft023_hundredParamConstructorInstantiation() {
        // 构造 100 个 int.class 的参数类型数组与 1..100 的实参数组
        Class<?>[] paramTypes = new Class<?>[100];
        Arrays.fill(paramTypes, int.class);
        Object[] args = new Object[100];
        for (int i = 0; i < 100; i++) {
            args[i] = i + 1;
        }

        int index = constructorIndexOf(Constructor100Entity.class, paramTypes);
        assertTrue(index >= 0, "100 参数构造器应可索引");

        ConstructorInvoker invoker100 = invokerFor(Constructor100Entity.class);
        Object instance = invoker100.newInstance(index, args);
        Constructor100Entity entity = (Constructor100Entity) instance;
        assertEquals(100, entity.parameterCount, "100 个参数应全部进入构造器");
        assertEquals(5050, entity.sum, "1 + 2 + ... + 100 应等于 5050");
    }

    /**
     * FT-024：构造器数量超过评分阈值背景规模时调用仍成功，对外行为一致。
     * <p>
     * 依据：【本文档约定】评分阈值背景（公共约定 10）。
     */
    @Test
    void ft024_instanceCreationBeyondConstructorThreshold() {
        ConstructorInvoker overThresholdInvoker = invokerFor(ConstructorOverThresholdEntity.class);
        if (overThresholdInvoker == null) {
            overThresholdInvoker = Objects.requireNonNull(
                    ConstructorAccessors.of(ConstructorOverThresholdEntity.class)).value();
        }
        assertNotNull(overThresholdInvoker, "超阈值目标类应仍可实例化");

        int intIndex = constructorIndexOf(ConstructorOverThresholdEntity.class, int.class);
        int longIndex = constructorIndexOf(ConstructorOverThresholdEntity.class, long.class);
        int stringIndex = constructorIndexOf(ConstructorOverThresholdEntity.class, String.class);
        int booleanIndex = constructorIndexOf(ConstructorOverThresholdEntity.class, boolean.class);
        int listIndex = constructorIndexOf(ConstructorOverThresholdEntity.class, java.util.List.class);
        assertTrue(intIndex >= 0 && longIndex >= 0 && stringIndex >= 0
                        && booleanIndex >= 0 && listIndex >= 0,
                "21 个构造器应全部可索引");

        assertEquals(0, ((ConstructorOverThresholdEntity)
                overThresholdInvoker.newInstance(intIndex, 42)).getTypeOrdinal(), "int 构造器应路由正确");
        assertEquals(1, ((ConstructorOverThresholdEntity)
                overThresholdInvoker.newInstance(longIndex, 43L)).getTypeOrdinal(), "long 构造器应路由正确");
        assertEquals(8, ((ConstructorOverThresholdEntity)
                overThresholdInvoker.newInstance(stringIndex, "x")).getTypeOrdinal(), "String 构造器应路由正确");
        assertEquals(4, ((ConstructorOverThresholdEntity)
                overThresholdInvoker.newInstance(booleanIndex, true)).getTypeOrdinal(), "boolean 构造器应路由正确");
        Object markerList = java.util.List.of();
        assertEquals(20, ((ConstructorOverThresholdEntity)
                overThresholdInvoker.newInstance(listIndex, markerList)).getTypeOrdinal(), "List 构造器应路由正确");
    }

    // ==================== 3.10 重复创建的实例独立性（FT-029） ====================

    /**
     * FT-029：同一编号重复创建、不同编号交替创建，失败调用不污染后续创建。
     * <p>
     * 依据：【本文档约定】索引可缓存后反复复用；公共约定 13 实例化副作用。
     */
    @Test
    void ft029_repeatedCreationReturnsIndependentInstances() {
        int intIndex = constructorIndexOf(TestConstructorEntity.class, int.class);
        int stringIndex = constructorIndexOf(TestConstructorEntity.class, String.class);

        TestConstructorEntity first = newTestEntity(intIndex, 7);
        TestConstructorEntity second = newTestEntity(intIndex, 7);
        TestConstructorEntity third = newTestEntity(stringIndex, "s");
        TestConstructorEntity fourth = newTestEntity(intIndex, 8);

        assertNotSame(first, second, "相同索引相同入参也应创建新实例");
        assertNotSame(first, third, "不同索引创建的实例应互不相同");
        assertNotSame(first, fourth, "相同索引不同入参也应创建新实例");
        assertNotSame(second, third, "不同索引创建的实例应互不相同");
        assertNotSame(second, fourth, "重复创建的实例应互不相同");
        assertNotSame(third, fourth, "交替创建的实例应互不相同");

        assertEquals(7, first.getIntValue());
        assertEquals(7, second.getIntValue());
        assertEquals("s", third.getStringValue());
        assertEquals(8, fourth.getIntValue());

        int twoArgIndex = constructorIndexOf(TestConstructorEntity.class, int.class, long.class);
        assertThrows(RuntimeException.class, () -> invoker.newInstance(twoArgIndex, 1),
                "参数数量不符的调用应失败");

        TestConstructorEntity afterFailure = newTestEntity(intIndex, 9);
        assertNotSame(first, afterFailure, "失败调用后再次创建仍应返回新实例");
        assertEquals(9, afterFailure.getIntValue(), "失败调用后新实例字段应只由本次入参决定");
        assertEquals(7, first.getIntValue(), "失败调用不得污染既有实例");
    }
}
