package com.github.archtiger.bytebean.core;

import com.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;
import com.github.archtiger.bytebean.core.fixtures.field.EmptyFieldEntity;
import com.github.archtiger.bytebean.core.fixtures.field.LargeFieldsEntity;
import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link FieldInvokerFactory} 完整功能测试（工厂职责用例）。
 * <p>
 * 依据 {@code docs/core/FieldInvoker测试用例.md} 第 3.7 节，本文件承载工厂职责用例
 * FT-039 ~ FT-043：策略选择、回退、两路径一致性、缓存与空字段；
 * 字段权限、索引查询等镜像用例（FT-001 ~ FT-038、FT-044）由
 * {@code FieldByteCodeInvokerTest} / {@code FieldVarHandleInvokerTest} 承载。
 */
class FieldInvokerFactoryTest {

    // ==================== 3.7 策略选择、缓存与空字段（FT-039 ~ FT-043） ====================

    /**
     * FT-039：字段数 ≤ 500 走字节码策略（夹具 A，10 个字段）。
     * <p>
     * {@code FieldByteCodeInvoker.of(A)} 非 null，并经 {@code FieldInvokerFactory.of(A)} 读写
     * {@code intField}：字节码调用器可用，读写正常。
     */
    @Test
    void ft039_notMoreThan500FieldsUseByteCodeStrategy() {
        // 字段数 ≤ 500：字节码调用器生成成功
        FieldByteCodeInvoker byteCodeInvoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        assertNotNull(byteCodeInvoker, "字段数 ≤ 500 时字节码调用器应可用");

        // 工厂入口同样走字节码策略，读写正常
        FieldInvokerFactory factory = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        assertNotNull(factory, "工厂应对夹具 A 返回访问器");
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();
        int intFieldIndex = factory.getFieldGetterIndexOrThrow("intField");
        factory.setInt(intFieldIndex, entity, 7);
        assertEquals(7, factory.getInt(intFieldIndex, entity), "经工厂读写 intField 应正常");
    }

    /**
     * FT-040：字段数 &gt; 500 回退 Handle 策略（夹具 I，1000 个字段）。
     * <p>
     * {@code FieldByteCodeInvoker.of(I)} 返回 null（超阈值放弃生成）；
     * 工厂自动回退到 Handle 路径，经工厂读写 {@code field1} 正常。
     */
    @Test
    void ft040_moreThan500FieldsFallsBackToHandleStrategy() {
        // 夹具 I 字段数 1000 > 500：字节码生成器返回失败，of 返回 null
        assertNull(FieldByteCodeInvoker.of(LargeFieldsEntity.class), "字段数 > 500 时字节码调用器应返回 null");

        // 工厂入口自动回退到 VarHandle 策略，读写仍然可用
        FieldInvokerFactory factory = FieldInvokerFactory.of(LargeFieldsEntity.class);
        assertNotNull(factory, "工厂应自动回退到 Handle 路径");
        LargeFieldsEntity large = new LargeFieldsEntity();
        int index = factory.getFieldGetterIndexOrThrow("field1");
        factory.set(index, large, 999);
        assertEquals(999, factory.get(index, large), "回退后经工厂读写 field1 应正常");
    }

    /**
     * FT-041：两条策略路径结果一致（夹具 A）。
     * <p>
     * 分别用 {@link FieldByteCodeInvoker} 与 {@link FieldVarHandleInvoker} 读写同一批字段，
     * 读回值完全一致（两条路径共用同一份索引空间与权限计算）。
     */
    @Test
    void ft041_byteCodeAndVarHandlePathsAgree() {
        FieldByteCodeInvoker byteCodeInvoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        FieldVarHandleInvoker varHandleInvoker = FieldVarHandleInvoker.of(AllTypesFieldTestEntity.class);
        assertNotNull(byteCodeInvoker, "字节码访问器应可用");
        assertNotNull(varHandleInvoker, "Handle 访问器应可用");

        FieldInvokerFactory factory = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        int intFieldIndex = factory.getFieldGetterIndexOrThrow("intField");
        int stringFieldIndex = factory.getFieldGetterIndexOrThrow("stringField");
        int doubleFieldIndex = factory.getFieldGetterIndexOrThrow("doubleField");

        // 两条路径分别写入同一批字段
        AllTypesFieldTestEntity a = new AllTypesFieldTestEntity();
        AllTypesFieldTestEntity b = new AllTypesFieldTestEntity();
        byteCodeInvoker.setInt(intFieldIndex, a, 123);
        varHandleInvoker.setInt(intFieldIndex, b, 123);
        byteCodeInvoker.set(stringFieldIndex, a, "same");
        varHandleInvoker.set(stringFieldIndex, b, "same");
        byteCodeInvoker.setDouble(doubleFieldIndex, a, 3.14);
        varHandleInvoker.setDouble(doubleFieldIndex, b, 3.14);

        // 读回值完全一致
        assertEquals(byteCodeInvoker.getInt(intFieldIndex, a), varHandleInvoker.getInt(intFieldIndex, b),
                "intField 两路径读回应一致");
        assertEquals(byteCodeInvoker.get(stringFieldIndex, a), varHandleInvoker.get(stringFieldIndex, b),
                "stringField 两路径读回应一致");
        assertEquals(byteCodeInvoker.getDouble(doubleFieldIndex, a), varHandleInvoker.getDouble(doubleFieldIndex, b),
                0.000001, "doubleField 两路径读回应一致");
    }

    /**
     * FT-042：工厂按目标类缓存（夹具 A）。
     * <p>
     * 连续两次 {@code FieldInvokerFactory.of(A)} 返回同一实例。
     */
    @Test
    void ft042_factoryCachesByTargetClass() {
        FieldInvokerFactory first = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        FieldInvokerFactory second = FieldInvokerFactory.of(AllTypesFieldTestEntity.class);
        assertSame(first, second, "同一目标类应返回缓存的同一工厂实例");
    }

    /**
     * FT-043：无可访问字段时工厂返回 null（夹具 H，仅含 static 字段）。
     * <p>
     * {@code FieldInvokerFactory.of(H)} 与 {@code FieldByteCodeInvoker.of(H)} 均返回 null；
     * {@code FieldVarHandleInvoker.of(H)} 的对应断言见 EB-051。
     */
    @Test
    void ft043_emptyEntityYieldsNullFactoryAndInvoker() {
        assertNull(FieldInvokerFactory.of(EmptyFieldEntity.class), "无可访问字段时工厂应返回 null");
        assertNull(FieldByteCodeInvoker.of(EmptyFieldEntity.class), "无可访问字段时字节码调用器应返回 null");
    }
}
