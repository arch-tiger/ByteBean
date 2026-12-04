package com.github.archtiger.bytebean.core.invoker.field.scenario;

import com.github.archtiger.bytebean.core.fixtures.field.ParentEntity;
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

import static net.bytebuddy.matcher.ElementMatchers.named;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * private 字段访问的字节码机理验证（领域功能测试 · 场景类）。
 * <p>
 * 回答的问题是「为什么生成类能读 private 字段」：普通注入类直接 GETFIELD 会被拒绝，
 * 而以目标类 nestmate 隐藏类定义时，同一 nest 内的 private 访问被 JVM 允许；
 * 同时用反射作为对照基线。可观察的读写行为由 FT-011 / FT-045 ~ FT-046 覆盖，这里只做机理验证。
 * <p>
 * 目标对象复用 {@link ParentEntity} 共享夹具（其 {@code privateField} 初值为 {@code parent-private}），
 * 不在测试类内联数据夹具；内联的 {@link PrivateFieldGetter} 与 {@link DirectFieldRead}
 * 是字节码生成所需的接口与 Implementation 实现，不属于数据夹具。
 */
class PrivateFieldAccessScenarioTest {

    /**
     * 普通注入类直接读取目标类 private 字段会触发 IllegalAccessError。
     * <p>
     * 生成的类与目标类既不在同一 nest，也不是同一类，JVM 在 GETFIELD 处拒绝访问。
     *
     * @throws Exception 字节码生成或类加载失败时抛出
     */
    @Test
    void generatedBytecodeCannotReadPrivateField() throws Exception {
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
     * 以目标类的 nestmate 隐藏类定义生成类时，可直接读取 private 字段。
     *
     * @throws Exception 字节码生成、隐藏类定义或实例化失败时抛出
     */
    @Test
    void nestmateHiddenClassCanReadPrivateField() throws Exception {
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
                "nestmate 隐藏类应能读到父类夹具的 private 字段初值");
    }

    /**
     * 反射加 setAccessible 作为对照：private 字段本身可被读取，差异只在访问路径的授权方式。
     *
     * @throws Exception 字段查找或反射访问失败时抛出
     */
    @Test
    void reflectionCanReadPrivateField() throws Exception {
        final Field field = ParentEntity.class.getDeclaredField("privateField");
        field.setAccessible(true);
        assertEquals("parent-private", field.get(new ParentEntity()), "反射应能读到 private 字段初值");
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
