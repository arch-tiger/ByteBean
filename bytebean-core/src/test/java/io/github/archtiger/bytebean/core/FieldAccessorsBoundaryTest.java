package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.entity.JdkChildArrayListDtoEntity;
import io.github.archtiger.bytebean.core.fixtures.entity.JdkChildHashMapDtoEntity;
import io.github.archtiger.bytebean.core.fixtures.entity.JdkChildThreadDtoEntity;
import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.AllFinalShardedFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ArrayListChildFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.Field450Entity;
import io.github.archtiger.bytebean.core.fixtures.field.Field451Entity;
import io.github.archtiger.bytebean.core.fixtures.field.FinalFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ShardedFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.loader.DetachedClassLoader;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeclarationOrderEntity;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.Test;

import java.awt.Point;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FieldAccessors} 极端边界测试（EB-001 ~ EB-022）。
 * <p>
 * 查询空值与不支持的目标类型；完整功能用例见 {@link FieldAccessorsTest}。
 */
class FieldAccessorsBoundaryTest {

    /**
     * EB-001：统一索引为负数时抛 IllegalArgumentException。
     */
    @Test
    void eb001_negativeUnifiedIndexThrowsIllegalArgument() {
        FieldAccessors accessors = FieldAccessors.of(AllTypesFieldTestEntity.class).orElseThrow();
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.get(-1, new AllTypesFieldTestEntity()));
        assertTrue(ex.getMessage().contains("Invalid field index: -1"));
    }

    /**
     * EB-002：统一索引越界时抛 IllegalArgumentException。
     */
    @Test
    void eb002_tooLargeUnifiedIndexThrowsIllegalArgument() {
        FieldAccessors accessors = FieldAccessors.of(AllTypesFieldTestEntity.class).orElseThrow();
        int invalidIndex = AllTypesFieldTestEntity.class.getDeclaredFields().length + 999;

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.set(invalidIndex, new AllTypesFieldTestEntity(), "x"));
        assertTrue(ex.getMessage().contains("Invalid field index: " + invalidIndex));
    }

    /**
     * EB-003：特化入口的非法索引与通用入口按同一口径拦截。
     */
    @Test
    void eb003_specializedApisRejectIllegalUnifiedIndex() {
        FieldAccessors accessors = FieldAccessors.of(AllTypesFieldTestEntity.class).orElseThrow();
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        IllegalArgumentException getterEx = assertThrows(IllegalArgumentException.class,
                () -> accessors.getInt(-1, entity));
        assertTrue(getterEx.getMessage().contains("Invalid field index: -1"));

        IllegalArgumentException setterEx = assertThrows(IllegalArgumentException.class,
                () -> accessors.setLong(9999, entity, 0L));
        assertTrue(setterEx.getMessage().contains("Invalid field index: 9999"));
    }

    /**
     * EB-004：getterIndexOfName 传 null 抛 NullPointerException。
     */
    @Test
    void eb004_nullFieldNameThrowsNpe() {
        FieldAccessors accessors = FieldAccessors.of(AllTypesFieldTestEntity.class).orElseThrow();
        assertThrows(NullPointerException.class, () -> accessors.getterIndexOfName((String) null));
    }

    /**
     * EB-005：of(null) 抛 NullPointerException。
     */
    @Test
    void eb005_ofNullClassThrowsNpe() {
        assertThrows(NullPointerException.class, () -> FieldAccessors.of(null));
    }

    /**
     * EB-006：of(int.class) 与 of(String[].class) 抛 IllegalArgumentException。
     */
    @Test
    void eb006_ofPrimitiveOrArrayClassThrowsIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> FieldAccessors.of(int.class));
        assertThrows(IllegalArgumentException.class, () -> FieldAccessors.of(String[].class));
    }

    /**
     * EB-007：父类字段以正确索引读取，超出范围的索引按统一口径拦截。
     */
    @Test
    void eb007_parentFieldReadsCorrectlyAndOutOfRangeIndexIsRejected() {
        FieldAccessors accessors = FieldAccessors.of(ChildEntity.class).orElseThrow();
        ChildEntity entity = new ChildEntity();

        int parentIndex = accessors.getterIndexOfName("privateField");
        assertEquals("parent-private", accessors.get(parentIndex, entity));

        int outOfRange = parentIndex + 9999;
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.get(outOfRange, entity));
        assertTrue(ex.getMessage().contains("Invalid field index: " + outOfRange));
    }

    /**
     * EB-008：字段数 450 / 451 两侧均返回非空 Optional，且首末字段读写行为等价。
     */
    @Test
    void eb008_thresholdBoundaryFieldsReadAndWriteEquivalently() throws Exception {
        Class<?> atThreshold = Field450Entity.class;
        Class<?> overThreshold = Field451Entity.class;

        Optional<FieldAccessors> atOptional = FieldAccessors.of(atThreshold);
        Optional<FieldAccessors> overOptional = FieldAccessors.of(overThreshold);
        assertFalse(atOptional.isEmpty());
        assertFalse(overOptional.isEmpty());

        verifyFirstAndLastField(atOptional.orElseThrow(), atThreshold, 450);
        verifyFirstAndLastField(overOptional.orElseThrow(), overThreshold, 451);
    }

    /**
     * EB-009：按反射字段对象查询传 null 抛 NPE。
     */
    @Test
    void eb009_byFieldQueryWithNullThrowsNpe() {
        FieldAccessors accessors = FieldAccessors.of(AllTypesFieldTestEntity.class).orElseThrow();
        assertThrows(NullPointerException.class, () -> accessors.getterIndexOfField(null));
        assertThrows(NullPointerException.class, () -> accessors.setterIndexOfField(null));
    }

    /**
     * EB-010：final 字段的反射对象查询无写入位置。
     */
    @Test
    void eb010_finalFieldSetterIndexOfFieldReturnsMinusOne() throws Exception {
        FieldAccessors accessors = FieldAccessors.of(FinalFieldEntity.class).orElseThrow();
        Field field = FinalFieldEntity.class.getDeclaredField("finalField");
        assertEquals(-1, accessors.setterIndexOfField(field));
        assertTrue(accessors.getterIndexOfField(field) >= 0);
    }

    /**
     * EB-013：继承 ArrayList 的子类只索引自身可访问字段，继承的 JDK 非 public 字段不入索引。
     */
    @Test
    void eb013JdkChildIndexesOwnFieldsOnly() {
        FieldAccessors accessors = 
                FieldAccessors.of(ArrayListChildFieldEntity.class).orElseThrow();
        ArrayListChildFieldEntity entity = new ArrayListChildFieldEntity();

        accessors.setInt(accessors.getterIndexOfName("own"), entity, 7);
        assertEquals(7, accessors.getInt(accessors.getterIndexOfName("own"), entity));
        assertEquals("hidden", accessors.get(accessors.getterIndexOfName("hidden"), entity));

        assertEquals(-1, accessors.getterIndexOfName("elementData"));
        assertEquals(-1, accessors.getterIndexOfName("modCount"));
    }

    /**
     * EB-014：目标类字段全为 private（String）时返回空 Optional，不抛访问异常。
     */
    @Test
    void eb014JdkClassWithoutPublicFieldReturnsEmpty() {
        assertTrue(FieldAccessors.of(String.class).isEmpty());
    }

    /**
     * EB-015：JDK 公开类的 public 字段优先经 public 模式字节码读写，失败才回退 publicLookup 句柄；索引只含 public 字段。
     */
    @Test
    void eb015JdkPublicFieldReadWriteThroughPublicLookup() {
        FieldAccessors accessors = FieldAccessors.of(Point.class).orElseThrow();
        Point point = new Point(1, 2);

        assertEquals(1, accessors.getInt(accessors.getterIndexOfName("x"), point));
        assertEquals(2, accessors.getInt(accessors.getterIndexOfName("y"), point));
        accessors.setInt(accessors.getterIndexOfName("x"), point, 9);
        assertEquals(9, point.x);
    }

    /**
     * EB-016：继承 JDK 公开类的 DTO，自有字段可读写、继承的 JDK 字段不入索引，不因声明类失败而抛异常。
     */
    @Test
    void eb016JdkChildDtoOwnFieldUsable() {
        FieldAccessors arrayList = FieldAccessors.of(JdkChildArrayListDtoEntity.class).orElseThrow();
        JdkChildArrayListDtoEntity arrayListDto = new JdkChildArrayListDtoEntity();
        arrayList.set(arrayList.getterIndexOfName("label"), arrayListDto, "alice");
        assertEquals("alice", arrayListDto.getLabel());
        assertEquals("alice", arrayList.get(arrayList.getterIndexOfName("label"), arrayListDto));

        FieldAccessors hashMap = FieldAccessors.of(JdkChildHashMapDtoEntity.class).orElseThrow();
        JdkChildHashMapDtoEntity hashMapDto = new JdkChildHashMapDtoEntity();
        hashMap.set(hashMap.getterIndexOfName("label"), hashMapDto, "bob");
        assertEquals("bob", hashMapDto.getLabel());

        FieldAccessors thread = FieldAccessors.of(JdkChildThreadDtoEntity.class).orElseThrow();
        JdkChildThreadDtoEntity threadDto = new JdkChildThreadDtoEntity();
        thread.set(thread.getterIndexOfName("label"), threadDto, "carol");
        assertEquals("carol", threadDto.getLabel());
    }

    /**
     * EB-022：PUBLIC_ONLY 声明类优先走 public 模式字节码，局部索引与 public 句柄视图一致。
     */
    @Test
    void eb022JdkPublicClassUsesPublicByteCodePath() throws ReflectiveOperationException {
        RawFieldInvoker publicByteCode = FieldByteCodeInvoker.ofPublic(Point.class);
        assertNotNull(publicByteCode, "Point 的 public 字段应留在 public 模式字节码路径");
        assertTrue(publicByteCode.getClass().isHidden(), "public 模式应为隐藏类");

        FieldAccessors accessors = FieldAccessors.of(Point.class).orElseThrow();
        int xIndex = accessors.getterIndexOfName("x");
        assertSame(publicByteCode, routedInvoker(accessors, xIndex), "聚合层应路由到 public 模式字节码实例");

        // Point 只声明 x、y 两个 public 字段，统一索引与声明类局部索引一致
        FieldVarHandleInvoker handleView = FieldVarHandleInvoker.tryOf(Point.class, true);
        assertNotNull(handleView);
        Point point = new Point(1, 2);
        assertEquals(1, publicByteCode.get(xIndex, point));
        assertEquals(1, handleView.get(xIndex, point));
        int yIndex = accessors.getterIndexOfName("y");
        assertEquals(2, publicByteCode.get(yIndex, point));
        assertEquals(2, handleView.get(yIndex, point));
    }

    // 取聚合层按打包索引路由到的基础 invoker，用于确认 PUBLIC_ONLY 未回退句柄
    private static RawFieldInvoker routedInvoker(FieldAccessors accessors, int packedIndex)
            throws ReflectiveOperationException {
        Field invokers = FieldAccessors.class.getDeclaredField("invokers");
        invokers.setAccessible(true);
        Field shiftField = FieldAccessors.class.getDeclaredField("shift");
        shiftField.setAccessible(true);
        int shift = shiftField.getInt(accessors);
        return ((RawFieldInvoker[]) invokers.get(accessors))[packedIndex >>> shift];
    }

    /**
     * 对静态夹具首末字段各写一次再读回，验证统一索引覆盖完整字段区间。
     *
     * @param accessors  静态夹具对应的聚合访问器
     * @param entityClass 静态夹具类型
     * @param fieldCount  静态夹具字段数
     * @throws Exception 静态夹具实例化失败时抛出
     */
    private static void verifyFirstAndLastField(FieldAccessors accessors, Class<?> entityClass,
                                                int fieldCount) throws Exception {
        Object entity = entityClass.getDeclaredConstructor().newInstance();
        int firstIndex = accessors.getterIndexOfName("field0");
        int lastIndex = accessors.getterIndexOfName("field" + (fieldCount - 1));
        assertTrue(firstIndex >= 0 && lastIndex >= 0, "首末字段都应进入统一索引");

        accessors.set(firstIndex, entity, 11);
        accessors.set(lastIndex, entity, 22);
        assertEquals(11, accessors.get(firstIndex, entity));
        assertEquals(22, accessors.get(lastIndex, entity));
    }

    /**
     * EB-011：按名 + 类型查询对空入参抛 NullPointerException，类型或名称不符返回 -1。
     */
    @Test
    void eb011NameAndTypeQueryRejectsNullAndMismatch() {
        FieldAccessors accessors = 
                FieldAccessors.of(AllTypesFieldTestEntity.class).orElseThrow();

        assertThrows(NullPointerException.class, () -> accessors.getterIndexOfNameAndType(null, int.class));
        assertThrows(NullPointerException.class, () -> accessors.getterIndexOfNameAndType("intField", null));
        assertThrows(NullPointerException.class, () -> accessors.setterIndexOfNameAndType(null, int.class));
        assertThrows(NullPointerException.class, () -> accessors.setterIndexOfNameAndType("intField", null));

        assertEquals(-1, accessors.getterIndexOfNameAndType("intField", String.class));
        assertEquals(-1, accessors.getterIndexOfNameAndType("nonExistent", int.class));
        assertTrue(accessors.getterIndexOfNameAndType("intField", int.class) >= 0);
    }

    /**
     * EB-017：丢弃强引用后，目标 Class 与其 ClassLoader 可被回收；弱缓存不阻止卸载。
     */
    @Test
    void eb017ClassAndLoaderAreCollectable() throws Exception {
        DetachedClassLoader loader = DetachedClassLoader.blockingResources();
        WeakReference<Class<?>> classReference = new WeakReference<>(touchAllDomains(loader));
        WeakReference<ClassLoader> loaderReference = new WeakReference<>(loader);
        loader = null;

        assertTrue(awaitCleared(classReference), "目标 Class 应可回收");
        assertTrue(awaitCleared(loaderReference), "目标 ClassLoader 应可卸载");
    }

    /**
     * EB-018：缓存值被 GC 回收后重建，目标 Class 存活时再次 `of()` 取到的成员集合、索引与读写结果一致；
     * 不承诺对象身份。
     */
    @Test
    void eb018AccessorRebuiltAfterGcWhileClassAlive() throws Exception {
        DetachedClassLoader loader = DetachedClassLoader.blockingResources();
        Class<?> type = loader.define(AllTypesFieldTestEntity.class);
        final AccessorSnapshot before = snapshot(type);

        for (int i = 0; i < 3; i++) {
            System.gc();
            Thread.sleep(30);
        }

        final AccessorSnapshot after = snapshot(type);
        assertEquals(before, after, "缓存值重建后成员集合、索引与读写结果应一致");
    }

    /**
     * 采集三域访问器的可观察数据：成员名序列、关键索引与一次字段读写结果。
     */
    private static AccessorSnapshot snapshot(Class<?> type) throws Exception {
        final FieldAccessors fields = FieldAccessors.of(type).orElseThrow();
        final MethodAccessors methods = MethodAccessors.of(type).orElseThrow();
        final ConstructorAccessors constructors = ConstructorAccessors.of(type).orElseThrow();

        final Object instance = type.getConstructor().newInstance();
        final int intIndex = fields.getterIndexOfName("intField");
        fields.setInt(intIndex, instance, 42);

        return new AccessorSnapshot(
                fieldNames(type),
                methodNames(type),
                intIndex,
                fields.getterIndexOfName("intField"),
                fields.setterIndexOfName("intField"),
                methods.indexOfName("getIntField"),
                constructors.indexOfParams(new Class<?>[0]),
                fields.getInt(intIndex, instance));
    }

    private static List<String> fieldNames(Class<?> type) {
        return ByteBeanMemberResolver.resolveFields(type).stream()
                .map(meta -> meta.field().getName())
                .toList();
    }

    private static List<String> methodNames(Class<?> type) {
        return ByteBeanMemberResolver.resolveMethods(type).stream()
                .map(meta -> meta.method().getName())
                .toList();
    }

    private record AccessorSnapshot(
            List<String> fieldNames,
            List<String> methodNames,
            int intIndex,
            int getterIndex,
            int setterIndex,
            int methodIndex,
            int constructorIndex,
            int readValue) {
    }

    // 建立三域访问器并写入一次字段，覆盖生成类、解析结果与聚合缓存
    private static Class<?> touchAllDomains(DetachedClassLoader loader) throws Exception {
        Class<?> loaded = loader.define(ResolverDeclarationOrderEntity.class);
        FieldAccessors fields = FieldAccessors.of(loaded).orElseThrow();
        fields.setInt(fields.getterIndexOfName("alpha"), loaded.getConstructor().newInstance(), 3);
        MethodAccessors.of(loaded);
        ConstructorAccessors.of(loaded);
        return loaded;
    }

    private static boolean awaitCleared(WeakReference<?> reference) throws InterruptedException {
        for (int i = 0; i < 60; i++) {
            System.gc();
            Thread.sleep(50);
            if (reference.get() == null) {
                return true;
            }
        }
        return false;
    }

    /**
     * EB-019：字段域公开接口与机制接口不互相继承，基础实现不可赋给公开接口。
     */
    @Test
    void eb019PublicAndRawInterfacesAreSeparated() {
        assertTrue(FieldInvoker.class.isAssignableFrom(FieldAccessors.class));
        assertTrue(FieldInvoker.class.isSealed());
        assertEquals(List.of(FieldAccessors.class), List.of(FieldInvoker.class.getPermittedSubclasses()));
        assertFalse(FieldInvoker.class.isAssignableFrom(RawFieldInvoker.class));
        assertFalse(FieldInvoker.class.isAssignableFrom(FieldVarHandleInvoker.class));
        assertTrue(RawFieldInvoker.class.isAssignableFrom(FieldVarHandleInvoker.class));

        RawFieldInvoker generated = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        assertNotNull(generated);
        assertFalse(FieldInvoker.class.isAssignableFrom(generated.getClass()), "生成类只实现机制接口");
    }

    /**
     * EB-020：分片夹具的全部索引可读，可写段可写回，全 final 尾段写入被拒。
     */
    @Test
    void eb020_shardedGetCoversAllIndicesAndSetRejectsFinalTail() {
        assertNotNull(FieldByteCodeInvoker.of(ShardedFieldEntity.class), "52 个字段应留在字节码路径");
        FieldAccessors accessors = FieldAccessors.of(ShardedFieldEntity.class).orElseThrow();
        ShardedFieldEntity entity = new ShardedFieldEntity();

        for (int i = 0; i < 8; i++) {
            int index = accessors.getterIndexOfName("writable" + i);
            assertTrue(index >= 0, "可写字段应进入统一索引：" + i);
            accessors.set(index, entity, 100 + i);
            assertEquals(100 + i, accessors.get(index, entity));
        }

        for (int i = 0; i < 32; i++) {
            int index = accessors.getterIndexOfName("finalField" + i);
            assertTrue(index >= 0, "final 字段应进入统一索引：" + i);
            assertEquals(800 + i, accessors.get(index, entity));
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> accessors.set(index, entity, 999));
            assertTrue(ex.getMessage().contains("Invalid field index: " + index));
        }
    }

    /**
     * EB-021：全 final 类在 set 分片阈值以上仍无可写分支，任何索引写入都被拒。
     */
    @Test
    void eb021AllFinalShardedFieldsRejectEverySet() {
        assertNotNull(FieldByteCodeInvoker.of(AllFinalShardedFieldEntity.class),
                "30 个 final 字段应留在字节码路径");
        FieldAccessors accessors = FieldAccessors.of(AllFinalShardedFieldEntity.class).orElseThrow();
        AllFinalShardedFieldEntity entity = new AllFinalShardedFieldEntity();

        for (int i = 0; i < 30; i++) {
            int getterIndex = accessors.getterIndexOfName("finalField" + i);
            assertTrue(getterIndex >= 0, "final 字段应可读：" + i);
            assertEquals(-1, accessors.setterIndexOfName("finalField" + i), "final 字段无写入位置：" + i);
            assertEquals(500 + i, accessors.get(getterIndex, entity));
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> accessors.set(getterIndex, entity, 1));
            assertTrue(ex.getMessage().contains("Invalid field index: " + getterIndex));
        }
    }
}
