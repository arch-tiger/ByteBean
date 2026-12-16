package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.entity.JdkChildArrayListDtoEntity;
import io.github.archtiger.bytebean.core.fixtures.entity.JdkChildHashMapDtoEntity;
import io.github.archtiger.bytebean.core.fixtures.entity.JdkChildThreadDtoEntity;
import io.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ArrayListChildFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import io.github.archtiger.bytebean.core.fixtures.field.Field450Entity;
import io.github.archtiger.bytebean.core.fixtures.field.Field451Entity;
import io.github.archtiger.bytebean.core.fixtures.field.FinalFieldEntity;
import io.github.archtiger.bytebean.core.fixtures.loader.DetachedClassLoader;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeclarationOrderEntity;
import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.Test;

import java.awt.Point;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FieldAccessors} 极端边界测试（EB-001 ~ EB-018）。
 * <p>
 * 用例依据 {@code docs/core/测试用例/FieldAccessors测试用例.md}，覆盖非法索引、
 * 查询空值与不支持的目标类型；完整功能用例见 {@link FieldAccessorsTest}。
 */
class FieldAccessorsBoundaryTest {

    /**
     * EB-001：统一索引为负数时抛 IllegalArgumentException。
     */
    @Test
    void eb001_negativeUnifiedIndexThrowsIllegalArgument() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.get(-1, new AllTypesFieldTestEntity()));
        assertTrue(ex.getMessage().contains("Invalid field index: -1"));
    }

    /**
     * EB-002：统一索引越界时抛 IllegalArgumentException。
     */
    @Test
    void eb002_tooLargeUnifiedIndexThrowsIllegalArgument() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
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
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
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
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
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
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class).value());
        ChildEntity entity = new ChildEntity();

        int parentIndex = accessors.getterIndexOfName("privateField");
        assertEquals("parent-private", accessors.get(parentIndex, entity));

        int outOfRange = parentIndex + 9999;
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accessors.get(outOfRange, entity));
        assertTrue(ex.getMessage().contains("Invalid field index: " + outOfRange));
    }

    /**
     * EB-008：字段数 450 / 451 两侧均返回非空 Holder，且首末字段读写行为等价。
     */
    @Test
    void eb008_thresholdBoundaryFieldsReadAndWriteEquivalently() throws Exception {
        Class<?> atThreshold = Field450Entity.class;
        Class<?> overThreshold = Field451Entity.class;

        Holder<FieldAccessors> atHolder = FieldAccessors.of(atThreshold);
        Holder<FieldAccessors> overHolder = FieldAccessors.of(overThreshold);
        assertFalse(atHolder.isEmpty());
        assertFalse(overHolder.isEmpty());

        verifyFirstAndLastField(Objects.requireNonNull(atHolder.value()), atThreshold, 450);
        verifyFirstAndLastField(Objects.requireNonNull(overHolder.value()), overThreshold, 451);
    }

    /**
     * EB-009：按反射字段对象查询传 null 抛 NPE。
     */
    @Test
    void eb009_byFieldQueryWithNullThrowsNpe() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        assertThrows(NullPointerException.class, () -> accessors.getterIndexOfField(null));
        assertThrows(NullPointerException.class, () -> accessors.setterIndexOfField(null));
    }

    /**
     * EB-010：final 字段的反射对象查询无写入位置。
     */
    @Test
    void eb010_finalFieldSetterIndexOfFieldReturnsMinusOne() throws Exception {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(FinalFieldEntity.class).value());
        Field field = FinalFieldEntity.class.getDeclaredField("finalField");
        assertEquals(-1, accessors.setterIndexOfField(field));
        assertTrue(accessors.getterIndexOfField(field) >= 0);
    }

    /**
     * EB-013：继承 ArrayList 的子类只索引自身可访问字段，继承的 JDK 非 public 字段不入索引。
     */
    @Test
    void eb013JdkChildIndexesOwnFieldsOnly() {
        FieldAccessors accessors = Objects.requireNonNull(
                FieldAccessors.of(ArrayListChildFieldEntity.class).value());
        ArrayListChildFieldEntity entity = new ArrayListChildFieldEntity();

        assertEquals("own", accessors.fieldNameOf(0));
        assertEquals("hidden", accessors.fieldNameOf(1));
        assertThrows(IllegalArgumentException.class, () -> accessors.fieldNameOf(2));

        accessors.setInt(accessors.getterIndexOfName("own"), entity, 7);
        assertEquals(7, accessors.getInt(accessors.getterIndexOfName("own"), entity));
        assertEquals("hidden", accessors.get(accessors.getterIndexOfName("hidden"), entity));

        assertEquals(-1, accessors.getterIndexOfName("elementData"));
        assertEquals(-1, accessors.getterIndexOfName("modCount"));
    }

    /**
     * EB-014：目标类字段全为 private（String）时返回空 Holder，不抛访问异常。
     */
    @Test
    void eb014JdkClassWithoutPublicFieldReturnsEmpty() {
        assertTrue(FieldAccessors.of(String.class).isEmpty());
    }

    /**
     * EB-015：JDK 公开类的 public 字段经 publicLookup 回退可读写，索引只含 public 字段。
     */
    @Test
    void eb015JdkPublicFieldReadWriteThroughPublicLookup() {
        FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(Point.class).value());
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
        FieldAccessors arrayList = Objects.requireNonNull(FieldAccessors.of(JdkChildArrayListDtoEntity.class).value());
        JdkChildArrayListDtoEntity arrayListDto = new JdkChildArrayListDtoEntity();
        arrayList.set(arrayList.getterIndexOfName("label"), arrayListDto, "alice");
        assertEquals("alice", arrayListDto.getLabel());
        assertEquals("alice", arrayList.get(arrayList.getterIndexOfName("label"), arrayListDto));

        FieldAccessors hashMap = Objects.requireNonNull(FieldAccessors.of(JdkChildHashMapDtoEntity.class).value());
        JdkChildHashMapDtoEntity hashMapDto = new JdkChildHashMapDtoEntity();
        hashMap.set(hashMap.getterIndexOfName("label"), hashMapDto, "bob");
        assertEquals("bob", hashMapDto.getLabel());

        FieldAccessors thread = Objects.requireNonNull(FieldAccessors.of(JdkChildThreadDtoEntity.class).value());
        JdkChildThreadDtoEntity threadDto = new JdkChildThreadDtoEntity();
        thread.set(thread.getterIndexOfName("label"), threadDto, "carol");
        assertEquals("carol", threadDto.getLabel());

        // 每个 DTO 仅自有字段进入索引：索引从 0 起连续，越界即无可反查字段
        assertEquals("label", arrayList.fieldNameOf(0));
        assertEquals("label", hashMap.fieldNameOf(0));
        assertEquals("label", thread.fieldNameOf(0));
        assertThrows(IllegalArgumentException.class, () -> arrayList.fieldNameOf(1));
        assertThrows(IllegalArgumentException.class, () -> hashMap.fieldNameOf(1));
        assertThrows(IllegalArgumentException.class, () -> thread.fieldNameOf(1));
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
        FieldAccessors accessors = Objects.requireNonNull(
                FieldAccessors.of(AllTypesFieldTestEntity.class).value());

        assertThrows(NullPointerException.class, () -> accessors.getterIndexOfNameAndType(null, int.class));
        assertThrows(NullPointerException.class, () -> accessors.getterIndexOfNameAndType("intField", null));
        assertThrows(NullPointerException.class, () -> accessors.setterIndexOfNameAndType(null, int.class));
        assertThrows(NullPointerException.class, () -> accessors.setterIndexOfNameAndType("intField", null));

        assertEquals(-1, accessors.getterIndexOfNameAndType("intField", String.class));
        assertEquals(-1, accessors.getterIndexOfNameAndType("nonExistent", int.class));
        assertTrue(accessors.getterIndexOfNameAndType("intField", int.class) >= 0);
    }

    /**
     * EB-012：反查索引 -1 与 N 均抛 IllegalArgumentException，消息带统一前缀。
     */
    @Test
    void eb012FieldNameOfOutOfRange() {
        FieldAccessors accessors = Objects.requireNonNull(
                FieldAccessors.of(AllTypesFieldTestEntity.class).value());
        int fieldCount = ByteBeanMemberResolver.resolveFields(AllTypesFieldTestEntity.class).size();

        IllegalArgumentException negative = assertThrows(IllegalArgumentException.class,
                () -> accessors.fieldNameOf(-1));
        IllegalArgumentException overflow = assertThrows(IllegalArgumentException.class,
                () -> accessors.fieldNameOf(fieldCount));

        assertEquals("Invalid field index: -1", negative.getMessage());
        assertEquals("Invalid field index: " + fieldCount, overflow.getMessage());
        assertFalse(ArrayIndexOutOfBoundsException.class.isInstance(negative));
        assertTrue(accessors.fieldNameOf(0) != null);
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
        final FieldAccessors fields = Objects.requireNonNull(FieldAccessors.of(type).value());
        final MethodAccessors methods = Objects.requireNonNull(MethodAccessors.of(type).value());
        final ConstructorAccessors constructors = Objects.requireNonNull(ConstructorAccessors.of(type).value());

        final Object instance = type.getConstructor().newInstance();
        final int intIndex = fields.getterIndexOfName("intField");
        fields.setInt(intIndex, instance, 42);

        return new AccessorSnapshot(
                fieldNames(fields),
                methodNames(methods),
                intIndex,
                fields.getterIndexOfName("intField"),
                fields.setterIndexOfName("intField"),
                methods.indexOfName("getIntField"),
                constructors.indexOfParams(),
                fields.getInt(intIndex, instance));
    }

    private static List<String> fieldNames(FieldAccessors fields) {
        final List<String> names = new ArrayList<>();
        for (int i = 0; ; i++) {
            try {
                names.add(fields.fieldNameOf(i));
            } catch (IllegalArgumentException end) {
                return List.copyOf(names);
            }
        }
    }

    private static List<String> methodNames(MethodAccessors methods) {
        final List<String> names = new ArrayList<>();
        for (int i = 0; ; i++) {
            try {
                names.add(methods.memberNameOf(i));
            } catch (IllegalArgumentException end) {
                return List.copyOf(names);
            }
        }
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
        FieldAccessors fields = Objects.requireNonNull(FieldAccessors.of(loaded).value());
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
        assertFalse(FieldInvoker.class.isAssignableFrom(RawFieldInvoker.class));
        assertFalse(FieldInvoker.class.isAssignableFrom(FieldVarHandleInvoker.class));
        assertTrue(RawFieldInvoker.class.isAssignableFrom(FieldVarHandleInvoker.class));

        RawFieldInvoker generated = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        assertNotNull(generated);
        assertFalse(generated instanceof FieldInvoker, "生成类只实现机制接口");
    }
}
