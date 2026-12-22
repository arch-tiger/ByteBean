package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.entity.JdkChildArrayListDtoEntity;
import io.github.archtiger.bytebean.core.fixtures.entity.JdkChildHashMapDtoEntity;
import io.github.archtiger.bytebean.core.fixtures.entity.JdkChildThreadDtoEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ArrayListChildMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.BusinessBoomError;
import io.github.archtiger.bytebean.core.fixtures.method.BusinessBoomException;
import io.github.archtiger.bytebean.core.fixtures.method.BusinessCheckedException;
import io.github.archtiger.bytebean.core.fixtures.method.ExplodingVariantsEntity;
import io.github.archtiger.bytebean.core.fixtures.method.HashMapChildMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ShardedMethodEntity;
import io.github.archtiger.bytebean.core.fixtures.method.ThreadChildMethodEntity;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * {@link MethodAccessors} 极端边界测试（EB-001 ~ EB-011、EB-012 ~ EB-017、EB-020 ~ EB-022、EB-048、EB-050、EB-051、EB-063）。
 * <p>
 */
class MethodAccessorsBoundaryTest {

    /** EB-001：统一索引为 -1 时全部调用入口抛 IllegalArgumentException。 */
    @Test
    void eb001AllInvokeEntriesRejectNegativeIndex() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        MethodEntity entity = new MethodEntity();
        assertIllegalIndex(() -> accessors.invoke(-1, entity));
        assertIllegalIndex(() -> accessors.invoke(-1, entity, new Object[]{}));
        assertIllegalIndex(() -> accessors.invoke1(-1, entity, 1));
        assertIllegalIndex(() -> accessors.invoke2(-1, entity, 1, 2));
        assertIllegalIndex(() -> accessors.invoke3(-1, entity, 1, 2, 3));
        assertIllegalIndex(() -> accessors.invoke4(-1, entity, 1, 2, 3, 4));
        assertIllegalIndex(() -> accessors.invoke5(-1, entity, 1, 2, 3, 4, 5));
        assertIllegalIndex(() -> accessors.intInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.longInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.floatInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.doubleInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.booleanInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.byteInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.shortInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.charInvoke(-1, entity));
        assertIllegalIndex(() -> accessors.invokeInt1(-1, entity, 1));
        assertIllegalIndex(() -> accessors.invokeLong1(-1, entity, 1L));
        assertIllegalIndex(() -> accessors.invokeFloat1(-1, entity, 1.0f));
        assertIllegalIndex(() -> accessors.invokeDouble1(-1, entity, 1.0));
        assertIllegalIndex(() -> accessors.invokeBoolean1(-1, entity, true));
        assertIllegalIndex(() -> accessors.invokeByte1(-1, entity, (byte) 1));
        assertIllegalIndex(() -> accessors.invokeShort1(-1, entity, (short) 1));
        assertIllegalIndex(() -> accessors.invokeChar1(-1, entity, 'A'));
    }

    /** EB-002：统一索引等于方法总数时抛 IllegalArgumentException，不是数组越界。 */
    @Test
    void eb002IndexEqualsMethodCount() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        int outOfRange = MethodGroup.of(MethodEntity.class).methodAllList().size();
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> accessors.invoke(outOfRange, new MethodEntity()));
        assertFalse(ArrayIndexOutOfBoundsException.class.isInstance(error));
    }

    /** EB-003：参数类型数组为 null 时抛 NullPointerException。 */
    @Test
    void eb003NullParamTypeArrayThrowsNpe() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        assertThrows(NullPointerException.class,
                () -> accessors.indexOfNameAndParams("getInt", (Class<?>[]) null));
    }

    /** EB-004：方法名为 null 抛 NPE，空串返回 -1。 */
    @Test
    void eb004NullMethodNameThrowsNpeEmptyNameReturnsMinusOne() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        assertThrows(NullPointerException.class, () -> accessors.indexOfNameAndParams((String) null));
        assertEquals(-1, accessors.indexOfNameAndParams(""));
    }

    /** EB-005：of(null) / of(primitive) / of(array) 按约定拒绝。 */
    @Test
    void eb005UnsupportedTargetClassRejected() {
        assertThrows(NullPointerException.class, () -> MethodAccessors.of(null));
        assertThrows(IllegalArgumentException.class, () -> MethodAccessors.of(int.class));
        assertThrows(IllegalArgumentException.class, () -> MethodAccessors.of(String[].class));
    }

    /** EB-006：indexOfMethod(null) 抛 NullPointerException。 */
    @Test
    void eb006NullReflectMethodThrowsNpe() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        assertThrows(NullPointerException.class, () -> accessors.indexOfMethod((Method) null));
    }

    /** EB-007：空实例被拒绝，引用类型传 null 按方法语义处理后仍可正常调用。 */
    @Test
    void eb007NullInstanceAndNullArgumentHandling() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        int noArgIndex = accessors.indexOfNameAndParams("voidMethod");
        assertThrows(NullPointerException.class, () -> accessors.invoke(noArgIndex, null));

        MethodEntity entity = new MethodEntity();
        int setStringIndex = accessors.indexOfNameAndParams("setString", String.class);
        assertDoesNotThrow(() -> accessors.invoke(setStringIndex, entity, (Object) null));
        int getStringIndex = accessors.indexOfNameAndParams("getString");
        assertNull(accessors.invoke(getStringIndex, entity));

        accessors.invoke(setStringIndex, entity, "ok");
        assertEquals("ok", accessors.invoke(getStringIndex, entity));
    }

    /** EB-008：按名查询名称为 null 抛 NPE，空串与大小写不符均返回 -1。 */
    @Test
    void eb008IndexOfNameNullAndMiss() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        NullPointerException error = assertThrows(NullPointerException.class,
                () -> accessors.indexOfName(null));
        assertEquals("methodName must not be null", error.getMessage());
        assertEquals(-1, accessors.indexOfName(""));
        assertEquals(-1, accessors.indexOfName("GETINT"));
    }

    /** EB-048：方法名为 null 抛 NPE，空串按未命中返回 -1。 */
    @Test
    void eb048NullNameAndEmptyNameQuery() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        assertThrows(NullPointerException.class, () -> accessors.indexOfNameAndParams((String) null));
        assertEquals(-1, accessors.indexOfNameAndParams(""));
    }

    /** EB-050：参数类型数组为 null 抛 NPE。 */
    @Test
    void eb050NullParameterTypeArrayQuery() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        assertThrows(NullPointerException.class,
                () -> accessors.indexOfNameAndParams("getInt", (Class<?>[]) null));
    }

    /** EB-051：统一索引 -1 与 N 均抛 IAE，消息含索引且不是数组越界。 */
    @Test
    void eb051AggregateIndexOutOfRange() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        int methodCount = MethodGroup.of(MethodEntity.class).methodAllList().size();
        assertIllegalIndex(() -> accessors.invoke(-1, new MethodEntity()));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> accessors.invoke(methodCount, new MethodEntity()));
        assertFalse(ArrayIndexOutOfBoundsException.class.isInstance(error));
        assertTrue(error.getMessage() != null && error.getMessage().contains(Integer.toString(methodCount)));
    }

    /**
     * EB-063：实参个数属非核心场景，聚合层不介入校验，数量不符由各实现自身快速失败。
     */
    @Test
    void eb063ArgumentCountNotValidatedByAggregate() {
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        MethodEntity entity = new MethodEntity();
        int addIndex = accessors.indexOfNameAndParams("add", int.class, int.class);
        int voidIndex = accessors.indexOfNameAndParams("voidMethod");

        // 少传与 null 数组必须失败，且不得由聚合层给出数量校验消息
        assertFailsWithoutAggregateCheck(() -> accessors.invoke(addIndex, entity, 1));
        assertFailsWithoutAggregateCheck(() -> accessors.invoke(addIndex, entity, (Object[]) null));
        // 多传与零参方法多传的具体形态不承诺：可能失败，也可能被实现忽略
        assertNotInterceptedByAggregate(() -> accessors.invoke(addIndex, entity, 1, 2, 3));
        assertNotInterceptedByAggregate(() -> accessors.invoke1(voidIndex, entity, 1));
    }

    // 必须快速失败，且异常不得来自聚合层的实参个数校验
    private static void assertFailsWithoutAggregateCheck(Executable action) {
        try {
            action.execute();
            fail("误用必须快速失败，不得静默成功");
        } catch (RuntimeException error) {
            assertNoAggregateArityMessage(error);
        } catch (Throwable other) {
            fail("误用不得抛出受检异常: " + other);
        }
    }

    // 允许成功或失败，只要不是聚合层拦截即可
    private static void assertNotInterceptedByAggregate(Executable action) {
        try {
            action.execute();
        } catch (RuntimeException error) {
            assertNoAggregateArityMessage(error);
        } catch (Throwable other) {
            fail("误用不得抛出受检异常: " + other);
        }
    }

    private static void assertNoAggregateArityMessage(RuntimeException error) {
        assertFalse(error.getMessage() != null
                        && error.getMessage().startsWith(MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX),
                "聚合层不得介入实参个数校验: " + error);
    }

    /**
     * EB-010：目标方法抛出的运行时异常与 Error 经聚合层均原样透出，不被包装。
     */
    @Test
    void eb010RuntimeExceptionAndErrorPropagateUnchanged() {
        MethodAccessors accessors = MethodAccessors.of(ExplodingVariantsEntity.class).orElseThrow();
        ExplodingVariantsEntity entity = new ExplodingVariantsEntity();

        BusinessBoomException runtime = assertThrows(BusinessBoomException.class,
                () -> accessors.invoke(accessors.indexOfNameAndParams("boomRuntime"), entity));
        assertEquals("runtime-boom", runtime.getMessage());
        assertNull(runtime.getCause());

        BusinessBoomError error = assertThrows(BusinessBoomError.class,
                () -> accessors.invoke(accessors.indexOfNameAndParams("boomError"), entity));
        assertEquals("error-boom", error.getMessage());
        assertNull(error.getCause());
    }

    /**
     * EB-011：受检异常经聚合层原样透出，与夹具暴露的实例同一，类型、消息与原因链不变。
     */
    @Test
    void eb011CheckedExceptionPropagatesUnchanged() {
        MethodAccessors accessors = MethodAccessors.of(ExplodingVariantsEntity.class).orElseThrow();
        ExplodingVariantsEntity entity = new ExplodingVariantsEntity();
        BusinessCheckedException thrown = assertThrows(BusinessCheckedException.class,
                () -> accessors.invoke(accessors.indexOfNameAndParams("boomChecked"), entity));
        assertSame(entity.checkedInstance(), thrown);
        assertEquals("checked-boom", thrown.getMessage());
        assertNull(thrown.getCause());
    }

    /**
     * EB-012：继承 ArrayList 的子类优先经 public 模式字节码调用继承的 public 方法，失败才回退 publicLookup 句柄；非 public 方法不进索引。
     */
    @Test
    void eb012JdkChildInheritedPublicMethodsUsable() {
        MethodAccessors accessors = 
                MethodAccessors.of(ArrayListChildMethodEntity.class).orElseThrow();
        ArrayListChildMethodEntity entity = new ArrayListChildMethodEntity();
        entity.add("first");

        assertEquals(1, accessors.intInvoke(accessors.indexOfNameAndParams("size"), entity));
        assertEquals("first", accessors.invoke(accessors.indexOfNameAndParams("get", int.class), entity, 0));
        assertEquals(3, accessors.intInvoke(accessors.indexOfNameAndParams("ownValue"), entity));

        assertEquals(-1, accessors.indexOfNameAndParams("grow"));
        assertEquals(-1, accessors.indexOfNameAndParams("newCapacity", int.class));
    }

    /**
     * EB-013：继承 HashMap 的子类优先经 public 模式字节码完成 put / get / size，失败才回退 publicLookup 句柄；统一索引连续。
     */
    @Test
    void eb013HashMapChildInheritedMethodsUsable() {
        MethodAccessors accessors = 
                MethodAccessors.of(HashMapChildMethodEntity.class).orElseThrow();
        HashMapChildMethodEntity entity = new HashMapChildMethodEntity();

        assertNull(accessors.invoke2(accessors.indexOfNameAndParams("put", Object.class, Object.class),
                entity, "k", "v"));
        assertEquals("v", accessors.invoke(accessors.indexOfNameAndParams("get", Object.class), entity, "k"));
        assertEquals(1, accessors.intInvoke(accessors.indexOfNameAndParams("size"), entity));
        assertEquals("own-tag", accessors.invoke(accessors.indexOfNameAndParams("ownTag"), entity));
        assertTrue(accessors.indexOfNameAndParams("size") >= 0);
    }

    /**
     * EB-014：继承 Thread 的子类优先经 public 模式字节码调用继承的 public 方法与 final 方法，失败才回退 publicLookup 句柄。
     */
    @Test
    void eb014ThreadChildInheritedMethodsUsable() {
        MethodAccessors accessors = 
                MethodAccessors.of(ThreadChildMethodEntity.class).orElseThrow();
        ThreadChildMethodEntity entity = new ThreadChildMethodEntity();

        assertEquals("own-label", accessors.invoke(accessors.indexOfNameAndParams("ownLabel"), entity));
        assertEquals(entity.getName(), accessors.invoke(accessors.indexOfNameAndParams("getName"), entity));
        accessors.invoke1(accessors.indexOfNameAndParams("setName", String.class), entity, "renamed");
        assertEquals("renamed", entity.getName());
    }

    /**
     * EB-015：JDK 公开类本身可用，只保留 public 方法；String 无字段只影响字段域。
     */
    @Test
    void eb015JdkClassMethodsAvailableWithPublicOnly() {
        MethodAccessors stringAccessors = MethodAccessors.of(String.class).orElseThrow();
        assertEquals(3, stringAccessors.intInvoke(stringAccessors.indexOfNameAndParams("length"), "abc"));

        assertFalse(MethodAccessors.of(ArrayList.class).isEmpty());
        assertFalse(MethodAccessors.of(Runnable.class).isEmpty());
        assertEquals(-1, MethodAccessors.of(Runnable.class).orElseThrow()
                .indexOfNameAndParams("toString"));
    }

    /**
     * EB-016：隐藏类返回空 Optional，不抛访问异常；普通 Bean 仍走字节码路径。
     */
    @Test
    void eb016HiddenClassEmptyAndPlainBeanKeepsByteCode() {
        Runnable lambda = () -> {
        };
        assertTrue(lambda.getClass().isHidden());
        assertTrue(MethodAccessors.of(lambda.getClass()).isEmpty());

        assertNotNull(MethodByteCodeInvoker.of(MethodEntity.class));
        MethodAccessors accessors = MethodAccessors.of(MethodEntity.class).orElseThrow();
        assertTrue(accessors.indexOfNameAndParams("getInt") >= 0);
    }

    /**
     * EB-017：继承 JDK 公开类的 DTO，自有 getter / setter 与继承的 public 方法同时可用，索引连续且不抛异常。
     */
    @Test
    void eb017JdkChildDtoOwnAndInheritedMethodsUsable() {
        MethodAccessors arrayList = 
                MethodAccessors.of(JdkChildArrayListDtoEntity.class).orElseThrow();
        JdkChildArrayListDtoEntity arrayListDto = new JdkChildArrayListDtoEntity();
        arrayList.invoke1(arrayList.indexOfNameAndParams("setLabel", String.class), arrayListDto, "alice");
        assertEquals("alice", arrayList.invoke(arrayList.indexOfNameAndParams("getLabel"), arrayListDto));
        assertEquals(0, arrayList.intInvoke(arrayList.indexOfNameAndParams("size"), arrayListDto));
        assertTrue(arrayList.indexOfNameAndParams("grow") < 0);

        MethodAccessors hashMap = 
                MethodAccessors.of(JdkChildHashMapDtoEntity.class).orElseThrow();
        JdkChildHashMapDtoEntity hashMapDto = new JdkChildHashMapDtoEntity();
        hashMap.invoke1(hashMap.indexOfNameAndParams("setLabel", String.class), hashMapDto, "bob");
        assertEquals("bob", hashMap.invoke(hashMap.indexOfNameAndParams("getLabel"), hashMapDto));
        assertNull(hashMap.invoke2(hashMap.indexOfNameAndParams("put", Object.class, Object.class),
                hashMapDto, "k", "v"));
        assertEquals(1, hashMap.intInvoke(hashMap.indexOfNameAndParams("size"), hashMapDto));

        MethodAccessors thread = 
                MethodAccessors.of(JdkChildThreadDtoEntity.class).orElseThrow();
        JdkChildThreadDtoEntity threadDto = new JdkChildThreadDtoEntity();
        thread.invoke1(thread.indexOfNameAndParams("setLabel", String.class), threadDto, "carol");
        assertEquals("carol", thread.invoke(thread.indexOfNameAndParams("getLabel"), threadDto));
        thread.invoke1(thread.indexOfNameAndParams("setName", String.class), threadDto, "renamed");
        assertEquals("renamed", thread.invoke(thread.indexOfNameAndParams("getName"), threadDto));
    }

    /**
     * EB-022：PUBLIC_ONLY 声明类优先走 public 模式字节码，局部索引与 public 句柄视图一致。
     */
    @Test
    void eb022JdkPublicClassUsesPublicByteCodePath() throws ReflectiveOperationException {
        RawMethodInvoker publicByteCode = MethodByteCodeInvoker.ofPublic(ArrayList.class);
        assertNotNull(publicByteCode, "ArrayList 的 public 方法应留在 public 模式字节码路径");
        assertTrue(publicByteCode.getClass().isHidden(), "public 模式应为隐藏类");

        MethodAccessors accessors = MethodAccessors.of(ArrayList.class).orElseThrow();
        int sizeIndex = accessors.indexOfNameAndParams("size");
        assertSame(publicByteCode, routedInvoker(accessors, sizeIndex), "聚合层应路由到 public 模式字节码实例");

        // 局部索引取自已裁剪的局部视图：非 public 方法不占位置，两条路径索引对齐
        int sizeLocalIndex = localIndexOf(ArrayList.class, "size");
        assertTrue(sizeLocalIndex >= 0);
        assertEquals(-1, localIndexOf(ArrayList.class, "grow", int.class));

        List<String> list = new ArrayList<>(List.of("a", "b"));
        assertEquals(2, publicByteCode.intInvoke(sizeLocalIndex, list));
        MethodHandleInvoker handleView = MethodHandleInvoker.tryOf(ArrayList.class, true);
        assertNotNull(handleView);
        assertEquals(2, handleView.intInvoke(sizeLocalIndex, list));
        assertEquals(2, accessors.intInvoke(sizeIndex, list));
    }

    // 取聚合层按统一索引路由到的基础 invoker，用于确认 PUBLIC_ONLY 未回退句柄
    private static RawMethodInvoker routedInvoker(MethodAccessors accessors, int unifiedIndex)
            throws ReflectiveOperationException {
        java.lang.reflect.Field invokers = MethodAccessors.class.getDeclaredField("methodInvokers");
        invokers.setAccessible(true);
        return ((RawMethodInvoker[]) invokers.get(accessors))[unifiedIndex];
    }

    // 在声明类可调用方法的局部索引空间中定位方法；不存在或不可用返回 -1
    private static int localIndexOf(Class<?> declaringClass, String name, Class<?>... parameterTypes) {
        for (MethodIdentify identify : MethodGroup.usableLocalOf(declaringClass).methodAllList()) {
            Method method = identify.access().method();
            if (method.getName().equals(name) && Arrays.equals(method.getParameterTypes(), parameterTypes)) {
                return identify.index();
            }
        }
        return -1;
    }

    /**
     * 统一索引越界异常须为 IllegalArgumentException 且消息包含索引值。
     *
     * @param action 触发越界的调用
     */
    private static void assertIllegalIndex(Runnable action) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, action::run);
        assertTrue(error.getMessage() != null && error.getMessage().contains("-1"));
    }

    /**
     * EB-018：零参定长入口只进入基础层一次，不再经过聚合层变长入口。
     */
    @Test
    void eb018ZeroArgEntryDelegatesToBaseOnce() throws Throwable {
        AtomicInteger zeroArgCalls = new AtomicInteger();
        AtomicInteger varargsCalls = new AtomicInteger();
        RawMethodInvoker base = (RawMethodInvoker) Proxy.newProxyInstance(
                RawMethodInvoker.class.getClassLoader(),
                new Class<?>[]{RawMethodInvoker.class},
                (proxy, method, args) -> {
                    if ("intInvoke".equals(method.getName()) && args.length == 2) {
                        zeroArgCalls.incrementAndGet();
                        return 7;
                    }
                    if ("intInvoke".equals(method.getName()) && args.length == 3) {
                        varargsCalls.incrementAndGet();
                        return 9;
                    }
                    throw new UnsupportedOperationException(method.toString());
                });
        MethodAccessors accessors = newAccessors(base);

        assertEquals(7, accessors.intInvoke(0, new Object()));
        assertEquals(1, zeroArgCalls.get(), "基础层零参入口应只进入一次");
        assertEquals(0, varargsCalls.get(), "不得回落到聚合层变长入口");
    }

    /**
     * EB-019：公开接口与机制接口不互相继承，基础实现不可赋给公开接口。
     */
    @Test
    void eb019PublicAndRawInterfacesAreSeparated() {
        assertTrue(MethodInvoker.class.isAssignableFrom(MethodAccessors.class));
        assertTrue(MethodInvoker.class.isSealed());
        assertEquals(List.of(MethodAccessors.class), List.of(MethodInvoker.class.getPermittedSubclasses()));
        assertFalse(MethodInvoker.class.isAssignableFrom(RawMethodInvoker.class));
        assertFalse(MethodInvoker.class.isAssignableFrom(MethodHandleInvoker.class));
        assertTrue(RawMethodInvoker.class.isAssignableFrom(MethodHandleInvoker.class));

        RawMethodInvoker generated = MethodByteCodeInvoker.of(MethodEntity.class);
        assertNotNull(generated);
        assertFalse(MethodInvoker.class.isAssignableFrom(generated.getClass()), "生成类只实现机制接口");
    }

    /**
     * EB-020：0 参桶、1 参桶与通用入口在分片后仍逐索引命中各自方法。
     */
    @Test
    void eb020_shardedBucketsDispatchEveryIndex() {
        assertNotNull(MethodByteCodeInvoker.of(ShardedMethodEntity.class), "60 个方法应留在字节码路径");
        MethodAccessors accessors = MethodAccessors.of(ShardedMethodEntity.class).orElseThrow();
        ShardedMethodEntity entity = new ShardedMethodEntity();

        for (int i = 0; i < 36; i++) {
            int index = accessors.indexOfNameAndParams("zeroArg" + i);
            assertTrue(index >= 0, "0 参方法应进入统一索引：" + i);
            assertEquals("z" + i, accessors.invoke(index, entity));
            assertEquals("z" + i, accessors.invoke(index, entity, new Object[0]));
        }

        for (int i = 0; i < 24; i++) {
            int index = accessors.indexOfNameAndParams("oneArg" + i, String.class);
            assertTrue(index >= 0, "1 参方法应进入统一索引：" + i);
            assertEquals("o" + i + ":v" + i, accessors.invoke1(index, entity, "v" + i));
            assertEquals("o" + i + ":v" + i, accessors.invoke(index, entity, new Object[]{"v" + i}));
        }
    }

    /**
     * EB-021：分片入口对负数、超上界与跨桶索引均抛 IllegalArgumentException。
     */
    @Test
    void eb021_shardedEntriesRejectInvalidAndCrossBucketIndex() {
        RawMethodInvoker byteCodeInvoker = MethodByteCodeInvoker.of(ShardedMethodEntity.class);
        assertNotNull(byteCodeInvoker);
        ShardedMethodEntity entity = new ShardedMethodEntity();

        assertMethodIndexRejected(() -> byteCodeInvoker.invoke(-1, entity, new Object[0]), -1);
        assertMethodIndexRejected(() -> byteCodeInvoker.invoke(60, entity, new Object[0]), 60);
        assertMethodIndexRejected(() -> byteCodeInvoker.invoke1(-1, entity, "x"), -1);
        assertMethodIndexRejected(() -> byteCodeInvoker.invoke1(60, entity, "x"), 60);
        assertMethodIndexRejected(() -> byteCodeInvoker.invoke1(0, entity, "x"), 0);
    }

    /**
     * 断言基础 invoker 以统一前缀拒绝索引。
     *
     * @param action       触发调用的动作
     * @param expectedIndex 传入的非法索引
     */
    private static void assertMethodIndexRejected(Executable action, int expectedIndex) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, action);
        assertEquals(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + expectedIndex, error.getMessage());
    }

    // 注入计数用基础 invoker，直接验证聚合层的路由路径
    private static MethodAccessors newAccessors(RawMethodInvoker base) throws Throwable {
        MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(MethodAccessors.class, MethodHandles.lookup());
        MethodHandle constructor = lookup.findConstructor(MethodAccessors.class,
                MethodType.methodType(void.class, RawMethodInvoker[].class, int.class,
                        int[].class, Map.class));
        return (MethodAccessors) constructor.invokeWithArguments(
                new RawMethodInvoker[]{base}, 1, new int[]{0}, Map.of());
    }
}
