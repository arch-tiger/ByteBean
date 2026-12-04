package com.github.archtiger.bytebean.core.invoker.field;
import com.github.archtiger.bytebean.core.fixtures.field.AllTypesFieldTestEntity;

import com.github.archtiger.bytebean.core.support.model.FieldAccess;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * {@link FieldByteCodeInvoker} 单元测试。
 * <p>
 * 直接验证字节码字段访问器：
 * <ul>
 *   <li>{@code of} 能为普通实体生成访问器；</li>
 *   <li>生成访问器与 resolver 的字段索引保持一致；</li>
 *   <li>基本类型字段可通过专用 getInt / setInt 读写；</li>
 *   <li>引用类型字段可通过 Object 形式 get / set 读写。</li>
 * </ul>
 */
class FieldByteCodeInvokerTest {

    /**
     * 查找字段在 resolver 索引空间中的位置。
     */
    private static int fieldIndex(Class<?> targetClass, String fieldName) {
        List<FieldAccess> fields = ByteBeanMemberResolver.resolveFields(targetClass);
        return IntStream.range(0, fields.size())
                .filter(i -> fields.get(i).field().getName().equals(fieldName))
                .findFirst()
                .orElseThrow();
    }

    /**
     * 验证字节码访问器可以创建，并使用 resolver 索引读写基本类型字段。
     */
    @Test
    void generatedInvokerReadsAndWritesPrimitiveField() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        assertNotNull(invoker);
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        int intFieldIndex = fieldIndex(AllTypesFieldTestEntity.class, "intField");
        invoker.setInt(intFieldIndex, entity, 123);

        assertEquals(123, invoker.getInt(intFieldIndex, entity));
        assertEquals(123, entity.getIntField());
    }

    /**
     * 验证通过 Object 形式接口方法也能读写引用类型字段。
     */
    @Test
    void generatedInvokerReadsAndWritesReferenceField() {
        FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class);
        assertNotNull(invoker);
        AllTypesFieldTestEntity entity = new AllTypesFieldTestEntity();

        int stringFieldIndex = fieldIndex(AllTypesFieldTestEntity.class, "stringField");
        invoker.set(stringFieldIndex, entity, "generated");

        assertEquals("generated", invoker.get(stringFieldIndex, entity));
        assertEquals("generated", entity.getStringField());
    }
}
