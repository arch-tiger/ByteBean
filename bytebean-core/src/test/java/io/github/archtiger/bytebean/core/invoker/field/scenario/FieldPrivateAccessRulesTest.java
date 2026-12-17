package io.github.archtiger.bytebean.core.invoker.field.scenario;

import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.fixtures.field.PrivateFieldEntity;
import io.github.archtiger.bytebean.core.internal.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 私有字段访问规则测试（DF-004）。
 * <p>
 * 单次读写由 FT-011 覆盖，本类只验证重复创建访问器后观察到的字段状态一致。
 * 夹具 {@link PrivateFieldEntity} 复用 {@code fixtures.field} 共享包，不在测试类内联。
 */
class FieldPrivateAccessRulesTest {

    /**
     * DF-004：两个独立创建的访问器交替读写同一实例的私有字段，状态互不独立。
     * <p>
     * {@link PrivateFieldEntity} 无父类，统一索引与基础局部索引一致；
     * 这里只断言可观察的字段状态，不断言访问器复用或缓存命中等实现细节。
     */
    @Test
    void df004_repeatedPrivateFieldAccessorsShareState() {
        final RawFieldInvoker first = FieldByteCodeInvoker.of(PrivateFieldEntity.class);
        final RawFieldInvoker second = FieldByteCodeInvoker.of(PrivateFieldEntity.class);
        assertNotNull(first, "第一次创建应成功");
        assertNotNull(second, "第二次创建应成功");

        final FieldAccessors accessors =
                Objects.requireNonNull(FieldAccessors.of(PrivateFieldEntity.class)).value();
        assertNotNull(accessors, "夹具 D 应存在可访问字段");
        final int nameIndex = accessors.getterIndexOfName("name");
        final int ageIndex = accessors.getterIndexOfName("age");
        final PrivateFieldEntity entity = new PrivateFieldEntity();

        first.set(nameIndex, entity, "first");
        first.setInt(ageIndex, entity, 1);
        assertEquals("first", second.get(nameIndex, entity), "第二个访问器应读到第一个访问器写入的引用值");
        assertEquals(1, second.getInt(ageIndex, entity), "第二个访问器应读到第一个访问器写入的基本类型值");

        second.set(nameIndex, entity, "second");
        second.setInt(ageIndex, entity, 2);
        assertEquals("second", first.get(nameIndex, entity), "第一个访问器应读到第二个访问器写入的引用值");
        assertEquals(2, first.getInt(ageIndex, entity), "第一个访问器应读到第二个访问器写入的基本类型值");
    }
}
