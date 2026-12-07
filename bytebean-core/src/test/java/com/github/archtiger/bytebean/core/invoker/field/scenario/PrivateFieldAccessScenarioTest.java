package com.github.archtiger.bytebean.core.invoker.field.scenario;

import com.github.archtiger.bytebean.core.FieldAccessors;
import com.github.archtiger.bytebean.core.fixtures.field.ChildEntity;
import com.github.archtiger.bytebean.core.fixtures.field.ParentEntity;
import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.dynamic.scaffold.InstrumentedType;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.implementation.bytecode.ByteCodeAppender;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;
import org.junit.jupiter.api.Test;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Objects;

import static net.bytebuddy.matcher.ElementMatchers.named;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 私有字段访问与分层索引机理验证（DF-005 ~ DF-008）。
 * <p>
 * 回答的问题是「为什么私有字段可访问」与「为什么统一索引不能传给基础访问器」：
 * 普通注入类直接读取会被拒绝，同 nest 隐藏类与授权反射可读；
 * 统一索引中父类字段的下标超出子类基础访问器的局部范围。可观察的读写行为由 FT 覆盖。
 * <p>
 * 数据夹具复用 {@link ParentEntity} / {@link ChildEntity} 共享包，不在测试类内联；
 * 内联的 {@link PrivateFieldGetter} 与 {@link DirectFieldRead} 是字节码生成所需接口与实现，不属于数据夹具。
 */
class PrivateFieldAccessScenarioTest {

    /**
     * DF-005：普通注入类直接读取目标类私有字段触发 IllegalAccessError。
     * <p>
     * 生成的类与目标类既不在同一 nest，也不是同一类，JVM 在字段读取处拒绝访问。
     *
     * @throws Exception 字节码生成或类加载失败时抛出
     */
    @Test
    void df005_unauthorizedGeneratedClassCannotReadPrivateField() throws Exception {
        final PrivateFieldGetter getter = new ByteBuddy()
                .subclass(Object.class)
                .implement(PrivateFieldGetter.class)
                .method(named("get"))
                .intercept(new DirectFieldRead(ParentEntity.class, "privateField", String.class))
                .make()
                .load(getClass().getClassLoader(), ClassLoadingStrategy.Default.INJECTION)
                .getLoaded()
                .asSubclass(PrivateFieldGetter.class)
                .getDeclaredConstructor()
                .newInstance();

        assertThrows(IllegalAccessError.class, () -> getter.get(new ParentEntity()),
                "普通注入类不属于目标类 nest，读取 private 字段应被 JVM 拒绝");
    }

    /**
     * DF-006：以目标类 nestmate 隐藏类定义生成类时，可直接读取私有字段。
     *
     * @throws Exception 字节码生成、隐藏类定义或实例化失败时抛出
     */
    @Test
    void df006_nestmateHiddenClassCanReadPrivateField() throws Exception {
        final byte[] bytecode = new ByteBuddy()
                .subclass(Object.class)
                .name(ParentEntity.class.getPackageName() + ".PrivateFieldNestmateGetter")
                .implement(PrivateFieldGetter.class)
                .method(named("get"))
                .intercept(new DirectFieldRead(ParentEntity.class, "privateField", String.class))
                .make()
                .getBytes();

        // privateLookupIn 提供定义 nestmate 隐藏类所需的 lookup 权限
        final MethodHandles.Lookup lookup =
                MethodHandles.privateLookupIn(ParentEntity.class, MethodHandles.lookup());
        final Class<?> hiddenClass = lookup.defineHiddenClass(
                bytecode, true, MethodHandles.Lookup.ClassOption.NESTMATE).lookupClass();

        final PrivateFieldGetter getter = (PrivateFieldGetter) hiddenClass
                .getDeclaredConstructor()
                .newInstance();

        assertEquals("parent-private", getter.get(new ParentEntity()),
                "nestmate 隐藏类应能读到父类夹具的私有字段初值");
    }

    /**
     * DF-007：授权反射作为私有字段读取对照，差异只在授权方式。
     *
     * @throws Exception 字段查找或反射访问失败时抛出
     */
    @Test
    void df007_reflectionCanReadPrivateField() throws Exception {
        final Field field = ParentEntity.class.getDeclaredField("privateField");
        field.setAccessible(true);
        assertEquals("parent-private", field.get(new ParentEntity()), "反射应能读到私有字段初值");
    }

    /**
     * DF-008：统一索引中的父类字段下标超出子类基础访问器局部范围，跨层混用被拦截。
     * <p>
     * 两条基础路径均只接受声明类局部索引；统一索引仍可经聚合层访问同一字段。
     */
    @Test
    void df008_unifiedAndLocalIndicesMustNotBeMixed() {
        final FieldAccessors accessors = Objects.requireNonNull(FieldAccessors.of(ChildEntity.class)).value();
        final int unifiedIndex = accessors.getFieldGetterIndex("protectedField");
        assertTrue(unifiedIndex >= 0, "父类 protectedField 应有统一索引");

        final List<FieldAccessMeta> declaredFields = ByteBeanMemberResolver.resolveFields(ChildEntity.class).stream()
                .filter(access -> access.field().getDeclaringClass() == ChildEntity.class)
                .toList();
        assertTrue(unifiedIndex >= declaredFields.size(), "统一索引应超出子类局部索引范围");
        assertFalse(declaredFields.stream().anyMatch(access -> access.field().getName().equals("protectedField")),
                "protectedField 不属于子类声明层");

        final FieldByteCodeInvoker byteCodeChildInvoker = FieldByteCodeInvoker.of(ChildEntity.class);
        final FieldVarHandleInvoker varHandleChildInvoker = FieldVarHandleInvoker.of(ChildEntity.class);
        assertNotNull(byteCodeChildInvoker, "夹具 C 应能生成字节码访问器");
        assertNotNull(varHandleChildInvoker, "夹具 C 应能创建 Handle 访问器");

        final ChildEntity child = new ChildEntity();
        assertThrows(IllegalArgumentException.class, () -> byteCodeChildInvoker.getInt(unifiedIndex, child),
                "字节码路径应拒绝跨层统一索引");
        assertThrows(IllegalArgumentException.class, () -> varHandleChildInvoker.getInt(unifiedIndex, child),
                "Handle 路径应拒绝跨层统一索引");
        assertEquals(10, accessors.getInt(unifiedIndex, child), "统一索引仍应经聚合层命中父类字段");
    }

    /**
     * 生成的字段读取器接口：接收目标对象并返回字段值。
     */
    public interface PrivateFieldGetter {
        /**
         * 读取目标对象的字段值。
         *
         * @param target 目标对象
         * @return 字段值
         */
        Object get(Object target);
    }

    /**
     * 生成 {@code ALOAD 1 -> CHECKCAST -> GETFIELD -> ARETURN}，
     * 直接从目标对象读取指定字段，不做任何访问检查绕过。
     *
     * @param owner     字段声明类
     * @param fieldName 字段名
     * @param fieldType 字段类型
     */
    private record DirectFieldRead(Class<?> owner,
                                   String fieldName,
                                   Class<?> fieldType) implements Implementation {

        @Override
        public ByteCodeAppender appender(Target implementationTarget) {
            return (mv, ctx, md) -> {
                final String internalName = Type.getInternalName(owner);
                mv.visitVarInsn(Opcodes.ALOAD, 1);
                mv.visitTypeInsn(Opcodes.CHECKCAST, internalName);
                mv.visitFieldInsn(Opcodes.GETFIELD, internalName, fieldName, Type.getDescriptor(fieldType));
                mv.visitInsn(Opcodes.ARETURN);
                return new ByteCodeAppender.Size(2, 2);
            };
        }

        @Override
        public InstrumentedType prepare(InstrumentedType instrumentedType) {
            return instrumentedType;
        }
    }
}
