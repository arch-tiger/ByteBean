package com.github.archtiger.bytebean.core.invoker.field.scenario;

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
 * 验证 ByteBuddy 生成的字节码能否直接访问目标类的 private 字段。
 */
class ByteBuddyPrivateFieldAccessTest {

    @Test
    void generatedBytecodeCannotReadPrivateField() throws Exception {
        PrivateFieldGetter getter = new ByteBuddy()
                .subclass(Object.class)
                .implement(PrivateFieldGetter.class)
                .method(named("get"))
                .intercept(new DirectFieldRead(Target.class, "secret", String.class))
                .make()
                .load(getClass().getClassLoader(), ClassLoadingStrategy.Default.INJECTION)
                .getLoaded()
                .asSubclass(PrivateFieldGetter.class)
                .getDeclaredConstructor()
                .newInstance();

        assertThrows(IllegalAccessError.class, () -> getter.get(new Target()));
    }

    @Test
    void nestmateHiddenClassCanReadPrivateField() throws Exception {
        byte[] bytecode = new ByteBuddy()
                .subclass(Object.class)
                .name(Target.class.getPackageName() + ".PrivateFieldNestmateGetter")
                .implement(PrivateFieldGetter.class)
                .method(named("get"))
                .intercept(new DirectFieldRead(Target.class, "secret", String.class))
                .make()
                .getBytes();

        MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(Target.class, MethodHandles.lookup());
        Class<?> hiddenClass = lookup.defineHiddenClass(
                bytecode, true, MethodHandles.Lookup.ClassOption.NESTMATE).lookupClass();

        PrivateFieldGetter getter = (PrivateFieldGetter) hiddenClass
                .getDeclaredConstructor()
                .newInstance();

        assertEquals("secret", getter.get(new Target()));
    }

    @Test
    void reflectionCanReadPrivateField() throws Exception {
        Field field = Target.class.getDeclaredField("secret");
        field.setAccessible(true);
        assertEquals("secret", field.get(new Target()));
    }

    /**
     * 生成的字段读取器接口：接收目标对象并返回字段值。
     */
    public interface PrivateFieldGetter {
        Object get(Object target);
    }

    /**
     * 包含 private final 字段的目标对象，用于验证生成字节码的访问权限。
     */
    public static class Target {
        private final String secret = "secret";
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
                String internalName = Type.getInternalName(owner);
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
