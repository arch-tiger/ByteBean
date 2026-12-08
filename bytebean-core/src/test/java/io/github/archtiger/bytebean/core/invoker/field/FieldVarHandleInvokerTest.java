package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.FieldAccessors;
import com.github.archtiger.bytebean.core.fixtures.field.*;
import io.github.archtiger.bytebean.core.fixtures.field.*;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link FieldVarHandleInvoker} 完整功能测试（Handle 路径镜像文件）。
 * <p>
 * 依据 {@code docs/core/测试用例/FieldInvoker测试用例.md} 第一部分（用例编号 {@code FT-xxx}），
 * 覆盖字段操作规则的全部 12 行，以及正常 API 路径、索引分配。
 * 本文件承载 FT-001 ~ FT-004、FT-008 ~ FT-038、FT-044 ~ FT-046、FT-048；
 * FT-005 ~ FT-007、FT-015 ~ FT-017、FT-047 已废弃、仅保留占位；
 * FT-039 ~ FT-043 为工厂职责用例，由 {@code FieldAccessorsTest} 承载。
 * <p>
 * 索引分层：{@link FieldAccessors} 提供「目标类 + 父类」的统一索引空间，基础 invoker 只提供
 * 「当前类声明字段」的局部索引；两者不可混用，访问父类字段须先定位声明类与局部索引。
 * 本文件只关注 {@link FieldVarHandleInvoker} 自身的读写行为。
 * 极端边界用例见 {@link FieldVarHandleInvokerBoundaryTest}。
 */
class FieldVarHandleInvokerTest {

    // ==================== 夹具 A：全类型字段实体（包私有字段） ====================

    /**
     * 夹具 A 实例，每个用例前重建，保证用例间互不影响。
     */
    private AllTypesFieldTestEntity entity;

    // 夹具 A 各字段索引（按字段名升序），由 setUp 统一定位后复用
    private int booleanFieldIndex;
    private int byteFieldIndex;
    private int charFieldIndex;
    private int doubleFieldIndex;
    private int floatFieldIndex;
    private int intFieldIndex;
    private int integerFieldIndex;
    private int longFieldIndex;
    private int shortFieldIndex;
    private int stringFieldIndex;

    /**
     * 每个用例前重建夹具 A 实例，并预解析全部字段索引。
     * <p>
     * 夹具 A 字段为包私有的 10 个字段，索引按「类层级 → 类型描述符 → 字段名」分配为 0..9，
     * 与用例文档「夹具 A 索引分配」表一致。
     */
    @BeforeEach
    void setUp() {
        entity = new AllTypesFieldTestEntity();
        booleanFieldIndex = indexOf(AllTypesFieldTestEntity.class, "booleanField");
        byteFieldIndex = indexOf(AllTypesFieldTestEntity.class, "byteField");
        charFieldIndex = indexOf(AllTypesFieldTestEntity.class, "charField");
        doubleFieldIndex = indexOf(AllTypesFieldTestEntity.class, "doubleField");
        floatFieldIndex = indexOf(AllTypesFieldTestEntity.class, "floatField");
        intFieldIndex = indexOf(AllTypesFieldTestEntity.class, "intField");
        integerFieldIndex = indexOf(AllTypesFieldTestEntity.class, "integerField");
        longFieldIndex = indexOf(AllTypesFieldTestEntity.class, "longField");
        shortFieldIndex = indexOf(AllTypesFieldTestEntity.class, "shortField");
        stringFieldIndex = indexOf(AllTypesFieldTestEntity.class, "stringField");
    }

    // ==================== 工具方法 ====================

    /**
     * 通过工厂获取目标类指定字段的 getter 索引。
     * <p>
     * 两条实现路径共用同一份索引空间，索引查询统一经工厂完成；
     * 本断言同时保证目标类存在可访问字段（工厂不为 null）。
     *
     * @param targetClass 目标类
     * @param fieldName   字段名
     * @return 字段索引，字段不存在时为 -1
     */
    private static int indexOf(Class<?> targetClass, String fieldName) {
        FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(targetClass)).value();
        assertNotNull(factory, "目标类应存在可访问字段：" + targetClass);
        return factory.getFieldGetterIndex(fieldName);
    }

    /**
     * 通过工厂获取目标类指定字段的 setter 索引。
     *
     * @param targetClass 目标类
     * @param fieldName   字段名
     * @return 可写字段索引，字段不存在或不可写时为 -1
     */
    private static int setterIndexOf(Class<?> targetClass, String fieldName) {
        FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(targetClass)).value();
        assertNotNull(factory, "目标类应存在可访问字段：" + targetClass);
        return factory.getFieldSetterIndex(fieldName);
    }

    /**
     * 定位字段的实际声明类，以及该字段在声明类基础 invoker 中的局部索引。
     *
     * <p>依据 {@code docs/core/规范/FieldInvoker设计规范.md} 第 2.1 / 3.3 节：基础 invoker 只管理
     * 当前类声明的字段，索引从 0 连续分配；{@link FieldAccessors} 提供的则是继承链上的统一索引。
     * 若把统一索引直接传给基础 invoker，会把父类字段的索引误当成子类局部索引而越界，
     * 因此访问字段前必须先解析出「声明类 + 局部索引」这一对值。
     *
     * @param targetClass 目标类（字段查询起点）
     * @param fieldName   字段名
     * @return 字段声明类与局部索引；字段不参与索引时返回 {@code null}
     */
    private static FieldLocation locationOf(Class<?> targetClass, String fieldName) {
        // 统一索引空间按字段名查找；resolver 已完成同名遮蔽替换，首个命中即保留的声明
        final FieldAccessMeta meta = ByteBeanMemberResolver.resolveFields(targetClass).stream()
                .filter(e -> e.field().getName().equals(fieldName))
                .findFirst()
                .orElse(null);
        if (meta == null) {
            return null;
        }
        final Class<?> declaringClass = meta.field().getDeclaringClass();
        // 基础 invoker 的字段列表仅含当前类声明字段，顺序与生成器一致（直接沿用 resolver 输出顺序）
        final List<FieldAccessMeta> declaredFields = ByteBeanMemberResolver.resolveFields(declaringClass).stream()
                .filter(e -> e.field().getDeclaringClass() == declaringClass)
                .toList();
        for (int i = 0; i < declaredFields.size(); i++) {
            if (declaredFields.get(i).field().getName().equals(fieldName)) {
                return new FieldLocation(declaringClass, i);
            }
        }
        return null;
    }

    /**
     * 字段声明类与基础 invoker 局部索引的载体，避免用例中重复解析索引空间。
     *
     * @param declaringClass 字段的实际声明类
     * @param index          字段在该声明类基础 invoker 中的局部索引
     */
    private record FieldLocation(Class<?> declaringClass, int index) {
    }

    // ==================== 3.1 统一索引空间与查询契约（FT-001 ~ FT-004；FT-005 ~ FT-007 已废弃） ====================

    /**
     * FT-001：可写字段的 getter / setter 索引一致（共用同一份字段索引空间）。
     * <p>
     * 夹具 D 的 {@code age} 为当前类 private 可写字段，两索引相等且 ≥ 0。
     */
    @Test
    void ft001_getterAndSetterIndexAreEqualForWritableField() {
        int getterIndex = indexOf(PrivateFieldEntity.class, "age");
        int setterIndex = setterIndexOf(PrivateFieldEntity.class, "age");
        assertTrue(getterIndex >= 0, "getter 索引应为非负有效索引");
        assertEquals(getterIndex, setterIndex, "可写字段的 getter / setter 索引应一致");
    }

    /**
     * FT-002：getter 查询存在字段返回有效索引（夹具 A 的 {@code intField}）。
     */
    @Test
    void ft002_getterIndexForExistingFieldIsValid() {
        assertTrue(intFieldIndex >= 0, "intField 的 getter 索引应为非负有效索引");
    }

    /**
     * FT-003：setter 查询可写字段返回有效索引（夹具 A 的 {@code intField}），
     * 对应写入拦截第 1 层的正向路径。
     */
    @Test
    void ft003_setterIndexForWritableFieldIsValid() {
        assertTrue(setterIndexOf(AllTypesFieldTestEntity.class, "intField") >= 0,
                "intField 的 setter 索引应为非负有效索引");
    }

    /**
     * FT-004：查询不存在的字段名，getter / setter 索引均返回 -1。
     */
    @Test
    void ft004_missingFieldReturnsMinusOne() {
        FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        assertEquals(-1, factory.getFieldGetterIndex("notExist"), "不存在字段的 getter 索引应为 -1");
        assertEquals(-1, factory.getFieldSetterIndex("notExist"), "不存在字段的 setter 索引应为 -1");
    }

    /**
     * FT-005【已废弃】：严格查询入口已移除，不存在字段的查询由 FT-004 断言返回 -1。
     */
    // @Test
    // void ft005_getterStrictLookupThrowsForMissingField() { ... }

    /**
     * FT-006【已废弃】：严格查询入口已移除，不存在字段的查询由 FT-004 断言返回 -1。
     */
    // @Test
    // void ft006_setterStrictLookupThrowsForMissingField() { ... }

    /**
     * FT-007【已废弃】：严格查询入口已移除，命中场景由 FT-002 / FT-003 覆盖。
     */
    // @Test
    // void ft007_strictLookupMatchesNormalLookup() { ... }

    // ==================== 3.2 当前类字段权限规则（FT-008 ~ FT-011） ====================

    /**
     * FT-008：当前类 public 字段可读可写（夹具 C 的 {@code publicField}）。
     * <p>
     * 读得子类遮蔽值 "child-public"，写入后底层字段变化为新值。
     */
    @Test
    void ft008_currentClassPublicFieldReadWrite() {
        FieldLocation location = locationOf(ChildEntity.class, "publicField");
        assertNotNull(location, "publicField 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        int index = location.index();

        assertEquals("child-public", invoker.get(index, child), "应读得子类字段初值");
        invoker.set(index, child, "updated");
        assertEquals("updated", child.publicField, "写入后底层字段应同步变化");
    }

    /**
     * FT-009：当前类 protected 字段可读可写（以夹具 B 为目标类）。
     * <p>
     * 夹具 B 的 {@code protectedField} 为其自身声明（当前类视角），读得 10、写入 20 后读得 20。
     */
    @Test
    void ft009_currentClassProtectedFieldReadWrite() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(ParentEntity.class);
        ParentEntity parent = new ParentEntity();
        int index = indexOf(ParentEntity.class, "protectedField");

        assertEquals(10, invoker.getInt(index, parent), "应读得初值 10");
        invoker.setInt(index, parent, 20);
        assertEquals(20, invoker.getInt(index, parent), "写入 20 后应读得 20");
    }

    /**
     * FT-010：当前类包私有字段可读可写（夹具 A 的 {@code intField}）。
     * <p>
     * 夹具 A 字段为包私有（用例前提），读写成功且底层字段值同步变化；
     * 底层值经夹具的 public getter 直接观察。
     */
    @Test
    void ft010_currentClassDefaultFieldReadWrite() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);

        invoker.setInt(intFieldIndex, entity, 77);
        assertEquals(77, invoker.getInt(intFieldIndex, entity), "读回值应与写入值一致");
        assertEquals(77, entity.getIntField(), "底层字段值应同步变化");
    }

    /**
     * FT-011：当前类 private 字段可读可写（夹具 D）。
     * <p>
     * {@code name} 用通用入口 {@code set} / {@code get}，{@code age} 用特化入口 {@code setInt} / {@code getInt}。
     */
    @Test
    void ft011_currentClassPrivateFieldReadWrite() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(PrivateFieldEntity.class);
        PrivateFieldEntity privateEntity = new PrivateFieldEntity();
        int nameIndex = indexOf(PrivateFieldEntity.class, "name");
        int ageIndex = indexOf(PrivateFieldEntity.class, "age");

        invoker.set(nameIndex, privateEntity, "hello");
        invoker.setInt(ageIndex, privateEntity, 42);

        assertEquals("hello", invoker.get(nameIndex, privateEntity), "private 引用字段读写应成功");
        assertEquals(42, invoker.getInt(ageIndex, privateEntity), "private 基本类型字段读写应成功");
    }

    // ==================== 3.3 父类字段权限规则（FT-012 ~ FT-017、FT-023） ====================

    /**
     * FT-012：父类 public 字段可读可写（夹具 C 的 {@code publicOnly}）。
     */
    @Test
    void ft012_parentPublicFieldReadWrite() {
        FieldLocation location = locationOf(ChildEntity.class, "publicOnly");
        assertNotNull(location, "publicOnly 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        int index = location.index();

        assertEquals("parent-public-only", invoker.get(index, child), "应读得父类字段初值");
        invoker.set(index, child, "updated");
        assertEquals("updated", child.publicOnly, "写入后父类底层字段应变化");
    }

    /**
     * FT-013：父类 protected 字段可读可写（夹具 C 的 {@code protectedField}）。
     */
    @Test
    void ft013_parentProtectedFieldReadWrite() {
        FieldLocation location = locationOf(ChildEntity.class, "protectedField");
        assertNotNull(location, "protectedField 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        int index = location.index();

        assertEquals(10, invoker.getInt(index, child), "应读得父类初值 10");
        invoker.setInt(index, child, 11);
        assertEquals(11, invoker.getInt(index, child), "写入 11 后应读得 11");
    }

    /**
     * FT-014：父类包私有字段可读可写（夹具 C 的 {@code defaultField}）。
     * <p>
     * 夹具字段对测试包不可见，写入后的变化经 invoker 读回验证。
     */
    @Test
    void ft014_parentDefaultFieldReadWrite() {
        FieldLocation location = locationOf(ChildEntity.class, "defaultField");
        assertNotNull(location, "defaultField 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        int index = location.index();

        assertEquals("parent-default", invoker.get(index, child), "应读得父类包私有字段初值");
        invoker.set(index, child, "updated-default");
        assertEquals("updated-default", invoker.get(index, child), "写入后应读得新值");
    }

    // ====== 以下用例已废弃，保留占位 ======
    /**
     * FT-015【已废弃】：原规则断言父类 private 字段不可读、getter 索引为 -1；
     * 操作规则变更后，父类 private 现为可读可写，由 FT-045 取代。
     */
    // @Test
    // void ft015_parentPrivateFieldGetterIndexIsMinusOne() { ... }

    /**
     * FT-016【已废弃】：原规则断言父类 private 字段不可写、setter 索引为 -1；
     * 操作规则变更后，父类 private 现为可读可写，由 FT-046 取代。
     */
    // @Test
    // void ft016_parentPrivateFieldSetterIndexIsMinusOne() { ... }

    /**
     * FT-017【已废弃】：原规则断言父类 private 字段严格查询抛 IllegalArgumentException；
     * 操作规则变更后，父类 private 现可查询，由 FT-045 / FT-046 覆盖（严格查询入口已移除）。
     */
    // @Test
    // void ft017_parentPrivateFieldStrictLookupThrows() { ... }
    // ====== 以上用例已废弃 ======

    /**
     * FT-045：父类 private 字段可读（夹具 C 的 {@code privateField}），getter 索引 ≥ 0，读得 "parent-private"。
     */
    @Test
    void ft045_parentPrivateFieldReadable() {
        FieldLocation location = locationOf(ChildEntity.class, "privateField");
        assertNotNull(location, "privateField 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        int getterIdx = location.index();
        assertTrue(indexOf(ChildEntity.class, "privateField") >= 0, "父类 private 字段 getter 索引应 ≥ 0");
        assertTrue(getterIdx >= 0, "父类 private 字段声明类内局部索引应有效");
        assertEquals("parent-private", invoker.get(getterIdx, child), "父类 private 字段应可读");
    }

    /**
     * FT-046：父类 private 字段可写（夹具 C 的 {@code privateField}），setter 索引 ≥ 0，写入新值后读回，
     * 底层 {@code ParentEntity.privateField} 同步变化（通过 Invoker 再次读取验证）。
     */
    @Test
    void ft046_parentPrivateFieldWritable() {
        FieldLocation location = locationOf(ChildEntity.class, "privateField");
        assertNotNull(location, "privateField 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        int getterIdx = location.index();
        int setterIdx = location.index();
        assertTrue(setterIndexOf(ChildEntity.class, "privateField") >= 0, "父类 private 字段 setter 索引应 ≥ 0");
        assertTrue(setterIdx >= 0, "父类 private 字段声明类内局部索引应有效");
        invoker.set(setterIdx, child, "modified");
        assertEquals("modified", invoker.get(getterIdx, child), "写入后应读回新值");
        // 重新构建 invoker 验证，索引空间跨调用一致
        FieldVarHandleInvoker invoker2 = FieldVarHandleInvoker.of(location.declaringClass());
        assertEquals("modified", invoker2.get(getterIdx, child), "重新构建 invoker 后应仍能读到新值");
    }

    /**
     * FT-047【已废弃】：严格查询入口已移除，父类 private 的 getter / setter 索引由 FT-045 / FT-046 覆盖。
     */
    // @Test
    // void ft047_parentPrivateFieldStrictLookupHits() { ... }

    /**
     * FT-048：父类 private 同名字段被替换（夹具 L 的 {@code dupPrivate}），
     * 索引空间中 {@code dupPrivate} 只出现 1 次（保留子类 {@code public int dupPrivate}），
     * 读到子类值 7，写入后仅子类值变化，父类 {@code private String dupPrivate} 不进入索引。
     */
    @Test
    void ft048_parentPrivateSameNameFieldReplaced() throws Exception {
        FieldLocation location = locationOf(ShadowPrivateChildEntity.class, "dupPrivate");
        assertNotNull(location, "dupPrivate 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ShadowPrivateChildEntity child = new ShadowPrivateChildEntity();
        int getterIdx = location.index();
        int setterIdx = location.index();
        assertEquals(indexOf(ShadowPrivateChildEntity.class, "dupPrivate"),
                setterIndexOf(ShadowPrivateChildEntity.class, "dupPrivate"),
                "同名可写字段的 getter / setter 索引应一致");
        assertTrue(indexOf(ShadowPrivateChildEntity.class, "dupPrivate") >= 0, "dupPrivate getter 索引应有效");
        assertTrue(getterIdx >= 0, "dupPrivate 声明类内局部索引应有效");
        assertEquals(getterIdx, setterIdx, "getter / setter 应共用同一索引");
        assertEquals(1L, ByteBeanMemberResolver.resolveFields(ShadowPrivateChildEntity.class).stream()
                .filter(e -> e.field().getName().equals("dupPrivate")).count(),
                "索引空间中 dupPrivate 只应出现一次");
        // 读到子类声明（int 值 7），不是父类 private String
        assertEquals(7, invoker.getInt(getterIdx, child), "应读到子类字段的 int 值 7");
        // 写入子类字段，父类 private String 字段不受影响
        invoker.setInt(setterIdx, child, 99);
        assertEquals(99, child.dupPrivate, "写入后仅子类字段应变为 99");
        Field parentField = ShadowPrivateParentEntity.class.getDeclaredField("dupPrivate");
        parentField.setAccessible(true);
        assertEquals("parent-private-dup", parentField.get(child),
                "父类 private 同名字段应保持初值 parent-private-dup");
    }

    /**
     * FT-023：父类链字段整体可访问。
     * <p>
     * 夹具 C 上查询 childField / protectedField / defaultField / publicOnly，均返回 ≥ 0 的有效索引。
     */
    @Test
    void ft023_parentChainFieldsAllAccessible() {
        assertTrue(indexOf(ChildEntity.class, "childField") >= 0, "childField 应有有效索引");
        assertTrue(indexOf(ChildEntity.class, "protectedField") >= 0, "protectedField 应有有效索引");
        assertTrue(indexOf(ChildEntity.class, "defaultField") >= 0, "defaultField 应有有效索引");
        assertTrue(indexOf(ChildEntity.class, "publicOnly") >= 0, "publicOnly 应有有效索引");
    }

    // ==================== 3.4 修饰符规则（FT-020 ~ FT-022、FT-044、FT-024、FT-025、FT-027、FT-028） ====================

    /**
     * FT-020：static 字段不进索引（夹具 F 的 {@code staticField}），getter / setter 索引均为 -1。
     */
    @Test
    void ft020_staticFieldExcluded() {
        assertEquals(-1, indexOf(ModifierFieldEntity.class, "staticField"), "static 字段 getter 索引应为 -1");
        assertEquals(-1, setterIndexOf(ModifierFieldEntity.class, "staticField"), "static 字段 setter 索引应为 -1");
    }

    /**
     * FT-021：transient 字段可读可写（夹具 F 的 {@code transientField}），getter / setter 索引均 ≥ 0，
     * 写入新值后读回，底层字段同步变化。
     */
    @Test
    void ft021_transientFieldReadWrite() throws Exception {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(ModifierFieldEntity.class);
        ModifierFieldEntity target = new ModifierFieldEntity();
        int getterIdx = indexOf(ModifierFieldEntity.class, "transientField");
        int setterIdx = setterIndexOf(ModifierFieldEntity.class, "transientField");
        assertTrue(getterIdx >= 0, "transient 字段 getter 索引应 ≥ 0");
        assertTrue(setterIdx >= 0, "transient 字段 setter 索引应 ≥ 0");
        invoker.setInt(setterIdx, target, 42);
        assertEquals(42, invoker.getInt(getterIdx, target), "transient 字段写入后应读回新值");
        Field field = ModifierFieldEntity.class.getDeclaredField("transientField");
        field.setAccessible(true);
        assertEquals(42, field.getInt(target), "底层 transient 字段应同步变化");
    }

    /**
     * FT-022：synthetic 字段不进入索引（夹具 G 内部类隐含的 {@code this$0}）。
     * <p>
     * {@code this$0} 虽反射可见，但属于编译器合成字段，按操作规则既不索引也不可读写；
     * 查询入口为 FieldAccessors，索引空间连续性由 EB-055 覆盖，此处不重复断言。
     */
    @Test
    void ft022_syntheticFieldExcludedFromIndex() {
        int getterIdx = indexOf(OuterEntity.InnerEntity.class, "this$0");
        int setterIdx = setterIndexOf(OuterEntity.InnerEntity.class, "this$0");
        assertEquals(-1, getterIdx, "synthetic 字段 getter 索引应为 -1");
        assertEquals(-1, setterIdx, "synthetic 字段 setter 索引应为 -1");
    }

    /**
     * FT-044：父类 static 不参与、transient 可读可写（夹具 C）。
     * {@code parentStaticField} getter / setter 索引均为 -1；
     * {@code parentTransientField} getter / setter 索引均 ≥ 0，写入后读回新值。
     */
    @Test
    void ft044_parentStaticExcludedTransientReadWrite() {
        FieldLocation location = locationOf(ChildEntity.class, "parentTransientField");
        assertNotNull(location, "parentTransientField 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        // static 不参与：索引查询仍由聚合工厂回答，返回 -1
        assertEquals(-1, indexOf(ChildEntity.class, "parentStaticField"), "父类 static 字段 getter 索引应为 -1");
        assertEquals(-1, setterIndexOf(ChildEntity.class, "parentStaticField"), "父类 static 字段 setter 索引应为 -1");
        // transient 可读可写：查询段经聚合层，读写段使用声明类局部索引
        int getterIdx = location.index();
        int setterIdx = location.index();
        assertTrue(indexOf(ChildEntity.class, "parentTransientField") >= 0,
                "父类 transient 字段 getter 索引应 ≥ 0");
        assertTrue(setterIndexOf(ChildEntity.class, "parentTransientField") >= 0,
                "父类 transient 字段 setter 索引应 ≥ 0");
        assertTrue(getterIdx >= 0, "父类 transient 字段声明类内局部索引应有效");
        assertTrue(setterIdx >= 0, "父类 transient 字段声明类内局部索引应有效");
        invoker.set(setterIdx, child, "modified-transient");
        assertEquals("modified-transient", invoker.get(getterIdx, child),
                "父类 transient 字段写入后应读回新值");
    }

    /**
     * FT-024：final 字段可读（夹具 E 的 {@code finalField}），getter 索引调用 {@code getInt} 返回初值 100。
     */
    @Test
    void ft024_finalFieldReadable() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(FinalFieldEntity.class);
        FinalFieldEntity finalEntity = new FinalFieldEntity();
        int index = indexOf(FinalFieldEntity.class, "finalField");
        assertEquals(100, invoker.getInt(index, finalEntity), "final 字段应可读，读得初值 100");
    }

    /**
     * FT-025：final 字段 setter 索引为 -1（写入拦截第 1 层：索引查询阶段）。
     */
    @Test
    void ft025_finalFieldSetterIndexIsMinusOne() {
        assertEquals(-1, setterIndexOf(FinalFieldEntity.class, "finalField"), "final 字段 setter 索引应为 -1");
    }

    /**
     * FT-026：final 字段运行时写被拦截（Handle 路径，写入拦截第 2 层）。
     * <p>
     * 夹具 E 用 {@code finalField} 的 getter 索引（有效索引）调用 {@code setInt}，
     * {@code FieldVarHandleInvoker} 的 {@code checkWritable} 判定不可写，抛 IllegalArgumentException。
     */
    @Test
    void ft026_finalFieldRuntimeWriteBlocked() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(FinalFieldEntity.class);
        FinalFieldEntity finalEntity = new FinalFieldEntity();
        int index = indexOf(FinalFieldEntity.class, "finalField");
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(index, finalEntity, 200),
                "用 getter 索引写入 final 字段应抛 IllegalArgumentException");
        assertEquals(100, invoker.getInt(index, finalEntity), "写入被拒后字段值应保持 100");
    }

    /**
     * FT-027：final 字段运行时写被拦截（两条实现路径一致，Handle 路径侧执行）。
     * <p>
     * 文档要求同一写操作在两条镜像路径各执行一次；本文件断言 Handle 路径抛
     * IllegalArgumentException 且字段值不变，字节码路径的同名断言在镜像文件中。
     */
    @Test
    void ft027_finalFieldRuntimeWriteBlockedOnHandlePath() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(FinalFieldEntity.class);
        FinalFieldEntity finalEntity = new FinalFieldEntity();
        int index = indexOf(FinalFieldEntity.class, "finalField");
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(index, finalEntity, 200),
                "Handle 路径用 getter 索引写入 final 字段应抛 IllegalArgumentException");
        assertEquals(100, invoker.getInt(index, finalEntity), "写入被拒后字段值应保持 100");
    }

    /**
     * FT-028：父类 final 字段可读不可写（夹具 C 的父类声明 {@code finalField}）。
     * <p>
     * 读得 42；setter 索引为 -1；用 getter 索引写入抛 IllegalArgumentException。
     */
    @Test
    void ft028_parentFinalFieldReadableButNotWritable() {
        FieldLocation location = locationOf(ChildEntity.class, "finalField");
        assertNotNull(location, "finalField 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        int index = location.index();

        assertEquals(42, invoker.getInt(index, child), "父类 final 字段应可读，读得 42");
        assertEquals(-1, setterIndexOf(ChildEntity.class, "finalField"), "父类 final 字段 setter 索引应为 -1");
        assertThrows(IllegalArgumentException.class, () -> invoker.setInt(index, child, 100),
                "用 getter 索引写入父类 final 字段应抛 IllegalArgumentException");
        assertEquals(42, invoker.getInt(index, child), "写入被拒后父类 final 字段应保持 42");
    }

    // ==================== 3.5 同名字段与索引分配（FT-018、FT-019、FT-036 ~ FT-038） ====================

    /**
     * FT-018：同名字段读优先子类（夹具 C 的 {@code publicField}），返回子类字段值 "child-public"。
     */
    @Test
    void ft018_sameNameFieldReadPrefersChild() {
        FieldLocation location = locationOf(ChildEntity.class, "publicField");
        assertNotNull(location, "publicField 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        int index = location.index();
        assertEquals("child-public", invoker.get(index, child), "同名字段应读得子类声明");
    }

    /**
     * FT-019：同名字段写只影响子类（夹具 C 的 {@code publicField}）。
     * <p>
     * 写入后 {@code C.publicField} 变化；父类同名字段仍为 "parent-public"。
     */
    @Test
    void ft019_sameNameFieldWriteOnlyAffectsChild() {
        FieldLocation location = locationOf(ChildEntity.class, "publicField");
        assertNotNull(location, "publicField 应参与索引");
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(location.declaringClass());
        ChildEntity child = new ChildEntity();
        int index = location.index();

        invoker.set(index, child, "new-value");
        assertEquals("new-value", child.publicField, "子类同名字段应被写入");
        // 父类同名字段按声明类静态解析，不受子类字段写入影响
        assertEquals("parent-public", ((ParentEntity) child).publicField, "父类同名字段应保持不变");
    }

    /**
     * FT-036：按三级原则分配索引（夹具 A 为单类字段，第一原则不产生差异）。
     * <p>
     * 类型描述符升序为 B、C、D、F、I、J、L、L、S、Z；
     * 两个 L 描述符字段再按名称升序（integerField 在 stringField 之前）。
     */
    @Test
    void ft036_fieldsIndexedByThreeLevelRule() {
        assertEquals(0, byteFieldIndex, "byteField 索引应为 0（描述符 B）");
        assertEquals(1, charFieldIndex, "charField 索引应为 1（描述符 C）");
        assertEquals(2, doubleFieldIndex, "doubleField 索引应为 2（描述符 D）");
        assertEquals(3, floatFieldIndex, "floatField 索引应为 3（描述符 F）");
        assertEquals(4, intFieldIndex, "intField 索引应为 4（描述符 I）");
        assertEquals(5, longFieldIndex, "longField 索引应为 5（描述符 J）");
        assertEquals(6, integerFieldIndex, "integerField 索引应为 6（描述符 L，名称升序在前）");
        assertEquals(7, stringFieldIndex, "stringField 索引应为 7（描述符 L，名称升序在后）");
        assertEquals(8, shortFieldIndex, "shortField 索引应为 8（描述符 S）");
        assertEquals(9, booleanFieldIndex, "booleanField 索引应为 9（描述符 Z）");
    }

    /**
     * FT-037：连续索引无空洞（夹具 A）。
     * <p>
     * 全部 10 个字段的索引集合恰为 {0..9}，无重复、无跳号。
     */
    @Test
    void ft037_indicesAreContiguousWithoutGaps() {
        Set<Integer> indices = new HashSet<>();
        indices.add(booleanFieldIndex);
        indices.add(byteFieldIndex);
        indices.add(charFieldIndex);
        indices.add(doubleFieldIndex);
        indices.add(floatFieldIndex);
        indices.add(intFieldIndex);
        indices.add(integerFieldIndex);
        indices.add(longFieldIndex);
        indices.add(shortFieldIndex);
        indices.add(stringFieldIndex);

        // 期望索引集合：{0..9}
        Set<Integer> expected = new HashSet<>();
        for (int i = 0; i < 10; i++) {
            expected.add(i);
        }
        assertEquals(expected, indices, "索引集合应恰为 {0..9}");
    }

    /**
     * FT-038：索引稳定可重复查询（夹具 A 的 {@code intField}），多次查询返回相同索引。
     */
    @Test
    void ft038_indexLookupIsStable() {
        FieldAccessors factory = Objects.requireNonNull(FieldAccessors.of(AllTypesFieldTestEntity.class)).value();
        int first = factory.getFieldGetterIndex("intField");
        for (int i = 0; i < 5; i++) {
            assertEquals(first, factory.getFieldGetterIndex("intField"), "多次查询应返回相同索引");
        }
    }

    // ==================== 3.6 基本类型与引用类型 API（FT-029 ~ FT-035） ====================

    /**
     * FT-029：8 种基本类型专用 API 往返一致（夹具 A）。
     * <p>
     * 对 boolean / byte / short / int / long / float / double / char 字段分别用
     * {@code setX} 写入、{@code getX} 读取，读取值与写入值一致。
     */
    @Test
    void ft029_allPrimitiveTypesRoundTrip() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);

        invoker.setBoolean(booleanFieldIndex, entity, true);
        invoker.setByte(byteFieldIndex, entity, (byte) 9);
        invoker.setShort(shortFieldIndex, entity, (short) 300);
        invoker.setInt(intFieldIndex, entity, 123456);
        invoker.setLong(longFieldIndex, entity, 123456789L);
        invoker.setFloat(floatFieldIndex, entity, 3.14f);
        invoker.setDouble(doubleFieldIndex, entity, 2.71828);
        invoker.setChar(charFieldIndex, entity, 'Z');

        assertTrue(invoker.getBoolean(booleanFieldIndex, entity), "boolean 读回值应一致");
        assertEquals((byte) 9, invoker.getByte(byteFieldIndex, entity), "byte 读回值应一致");
        assertEquals((short) 300, invoker.getShort(shortFieldIndex, entity), "short 读回值应一致");
        assertEquals(123456, invoker.getInt(intFieldIndex, entity), "int 读回值应一致");
        assertEquals(123456789L, invoker.getLong(longFieldIndex, entity), "long 读回值应一致");
        assertEquals(3.14f, invoker.getFloat(floatFieldIndex, entity), 0.0001f, "float 读回值应一致");
        assertEquals(2.71828, invoker.getDouble(doubleFieldIndex, entity), 0.000001, "double 读回值应一致");
        assertEquals('Z', invoker.getChar(charFieldIndex, entity), "char 读回值应一致");
    }

    /**
     * FT-030：Object 路径读写基本类型字段（夹具 A 的 {@code intField}）。
     * <p>
     * 用 {@code set} / {@code get} 操作，写入自动装箱、读取自动拆箱，读写成功。
     */
    @Test
    void ft030_objectPathReadWritePrimitive() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        invoker.set(intFieldIndex, entity, 123);
        assertEquals(123, invoker.get(intFieldIndex, entity), "Object 路径读回值应与写入值一致");
    }

    /**
     * FT-031：专用 API 与 Object API 混用同一字段（夹具 A 的 {@code intField}），两次读取结果一致。
     */
    @Test
    void ft031_dedicatedAndObjectApiMixed() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);

        invoker.set(intFieldIndex, entity, 100);
        assertEquals(100, invoker.getInt(intFieldIndex, entity), "Object 写入后专用 API 读取应一致");

        invoker.setInt(intFieldIndex, entity, 200);
        assertEquals(200, invoker.get(intFieldIndex, entity), "专用 API 写入后 Object 读取应一致");
    }

    /**
     * FT-032：全字段批量读写一致性（夹具 A）。
     * <p>
     * 按索引升序写入全部 10 个字段后按同一顺序读取，每个字段读回值与写入值一致。
     */
    @Test
    void ft032_allFieldsSequentialWriteThenRead() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);

        // 按索引升序（0..9）写入全部字段
        invoker.setBoolean(booleanFieldIndex, entity, true);
        invoker.setByte(byteFieldIndex, entity, (byte) 1);
        invoker.setChar(charFieldIndex, entity, 'C');
        invoker.setDouble(doubleFieldIndex, entity, 6.0);
        invoker.setFloat(floatFieldIndex, entity, 5.0f);
        invoker.setInt(intFieldIndex, entity, 3);
        invoker.set(integerFieldIndex, entity, 999);
        invoker.setLong(longFieldIndex, entity, 4L);
        invoker.setShort(shortFieldIndex, entity, (short) 2);
        invoker.set(stringFieldIndex, entity, "str");

        // 按同一顺序读取，逐字段比对
        assertTrue(invoker.getBoolean(booleanFieldIndex, entity), "booleanField 读回值应一致");
        assertEquals((byte) 1, invoker.getByte(byteFieldIndex, entity), "byteField 读回值应一致");
        assertEquals('C', invoker.getChar(charFieldIndex, entity), "charField 读回值应一致");
        assertEquals(6.0, invoker.getDouble(doubleFieldIndex, entity), 0.000001, "doubleField 读回值应一致");
        assertEquals(5.0f, invoker.getFloat(floatFieldIndex, entity), 0.0001f, "floatField 读回值应一致");
        assertEquals(3, invoker.getInt(intFieldIndex, entity), "intField 读回值应一致");
        assertEquals(999, invoker.get(integerFieldIndex, entity), "integerField 读回值应一致");
        assertEquals(4L, invoker.getLong(longFieldIndex, entity), "longField 读回值应一致");
        assertEquals((short) 2, invoker.getShort(shortFieldIndex, entity), "shortField 读回值应一致");
        assertEquals("str", invoker.get(stringFieldIndex, entity), "stringField 读回值应一致");
    }

    /**
     * FT-033：引用类型字段读写（夹具 A 的 {@code stringField}）。
     * <p>
     * 读回值与写入值一致，且直接访问底层字段可见（经夹具 public getter 观察）。
     */
    @Test
    void ft033_referenceFieldReadWrite() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        invoker.set(stringFieldIndex, entity, "reference");
        assertEquals("reference", invoker.get(stringFieldIndex, entity), "读回值应与写入值一致");
        assertEquals("reference", entity.getStringField(), "底层字段应可见写入值");
    }

    /**
     * FT-034：引用类型字段设 null 后可再写（夹具 A 的 {@code stringField}）。
     * <p>
     * 先写 null 读回 null，再写新值读回新值。
     */
    @Test
    void ft034_referenceFieldNullThenNewValue() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        invoker.set(stringFieldIndex, entity, null);
        assertNull(invoker.get(stringFieldIndex, entity), "写 null 后应读回 null");

        invoker.set(stringFieldIndex, entity, "new");
        assertEquals("new", invoker.get(stringFieldIndex, entity), "再写新值后应读回新值");
    }

    /**
     * FT-035：Integer 引用字段装箱值往返（夹具 A 的 {@code integerField}）。
     * <p>
     * 写入若干 Integer 值后读回值一致，且运行时类型为 Integer（{@code get} 返回 Object）。
     */
    @Test
    void ft035_integerReferenceBoxingRoundTrip() {
        FieldVarHandleInvoker invoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);

        Integer[] values = {0, 1, -1, 12345, Integer.MAX_VALUE};
        for (Integer value : values) {
            invoker.set(integerFieldIndex, entity, value);
            Object result = invoker.get(integerFieldIndex, entity);
            assertEquals(value, result, "读回值应与写入值一致");
            assertTrue(result instanceof Integer, "读回值运行时类型应为 Integer");
        }
    }
}
