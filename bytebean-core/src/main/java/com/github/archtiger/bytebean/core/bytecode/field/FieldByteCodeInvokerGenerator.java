package com.github.archtiger.bytebean.core.bytecode.field;

import com.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.support.model.SimpleClassValue;
import com.github.archtiger.bytebean.core.support.utils.ByteBeanMemberUtil;
import com.github.archtiger.bytebean.core.support.utils.ClassNameUtil;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.description.modifier.TypeManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.jar.asm.ClassWriter;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.util.List;


/**
 * 字段访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link FieldInvoker} 实现类：通过索引和 tableswitch 直接读写字段，避免反射开销。
 * 生成类被定义为目标类的 nestmate 隐藏类，因此可访问 private 字段。
 * 每个目标类只生成一次，缓存随目标类卸载而回收。
 *
 * @author archtiger
 */
public final class FieldByteCodeInvokerGenerator {
    /**
     * 用于为目标类创建 private lookup，生成目标类的 nestmate 隐藏类。
     */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 按目标类缓存生成的 Class，保证同一 Class 只生成一个隐藏类。
     */
    private static final SimpleClassValue<Class<? extends FieldInvoker>> CACHE =
            new SimpleClassValue<>(FieldByteCodeInvokerGenerator::doGenerate);

    private FieldByteCodeInvokerGenerator() {
    }

    /**
     * 返回目标类唯一的字段访问器类；无法生成时返回 null，失败结果同样会被缓存。
     *
     * @param targetClass 目标类
     * @return 生成的 FieldInvoker 实现类，无法生成时为 null
     */
    @Nullable
    public static Class<? extends FieldInvoker> generateClass(Class<?> targetClass) {
        return CACHE.get(targetClass);
    }

    /**
     * 生成目标类对应的字段访问器类。
     *
     * @param targetClass 目标类
     * @return 生成的 FieldInvoker 实现类，无法生成时为 null
     */
    @Nullable
    private static Class<? extends FieldInvoker> doGenerate(final Class<?> targetClass) {
        final List<Field> fields = ByteBeanMemberUtil.getFields(targetClass);
        // 无可访问字段时生成访问器没有意义；返回 null 由 ClassValue 缓存，避免后续重复解析
        if (fields.isEmpty()) {
            return null;
        }
        // tableswitch 分支和生成类体积受 JVM 方法字节码上限约束，超出 ByteCode 能力范围时交给 Handle 策略
        if (fields.size() > ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE) {
            return null;
        }

        final String invokerName = ClassNameUtil.calcInvokerName(targetClass, FieldInvoker.class);
        return createClass(targetClass, invokerName, fields);
    }

    /**
     * 使用 ByteBuddy 生成 FieldInvoker 实现类，并定义为目标类的 nestmate 隐藏类。
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名，与目标类同包
     * @param fields      目标类的字段列表
     * @return 生成的 FieldInvoker 实现类
     */
    private static Class<? extends FieldInvoker> createClass(Class<?> targetClass,
                                                               String invokerName,
                                                               List<Field> fields) {
        byte[] bytecode;
        try (DynamicType.Unloaded<?> unloaded = new ByteBuddy()
                .subclass(Object.class)
                .implement(FieldInvoker.class)
                .modifiers(Visibility.PUBLIC, TypeManifestation.FINAL)
                // 设置生成类的名称
                .name(invokerName)
                // 定义 get 方法: Object get(int index, Object instance)
                // PUBLIC: 方法访问权限为 public
                // Object.class: 返回值类型
                // int.class, Object.class: 参数类型（索引和目标对象）
                .defineMethod("get", Object.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class)
                // 使用 GetterImpl 作为方法实现的字节码生成器
                .intercept(new FieldGetterByteCode(targetClass, fields))
                // 定义 set 方法: void set(int index, Object instance, Object value)
                .defineMethod("set", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, Object.class)
                // 使用 SetterImpl 作为方法实现的字节码生成器
                .intercept(new FieldSetterByteCode(targetClass, fields))
                // 基本类型 getter 方法
                .defineMethod("getByte", byte.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class)
                .intercept(new PrimitiveFieldGetterByteCode(targetClass, fields, byte.class))
                .defineMethod("getShort", short.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class)
                .intercept(new PrimitiveFieldGetterByteCode(targetClass, fields, short.class))
                .defineMethod("getInt", int.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class)
                .intercept(new PrimitiveFieldGetterByteCode(targetClass, fields, int.class))
                .defineMethod("getLong", long.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class)
                .intercept(new PrimitiveFieldGetterByteCode(targetClass, fields, long.class))
                .defineMethod("getFloat", float.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class)
                .intercept(new PrimitiveFieldGetterByteCode(targetClass, fields, float.class))
                .defineMethod("getDouble", double.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class)
                .intercept(new PrimitiveFieldGetterByteCode(targetClass, fields, double.class))
                .defineMethod("getBoolean", boolean.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class)
                .intercept(new PrimitiveFieldGetterByteCode(targetClass, fields, boolean.class))
                .defineMethod("getChar", char.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class)
                .intercept(new PrimitiveFieldGetterByteCode(targetClass, fields, char.class))
                // 基本类型 setter 方法
                .defineMethod("setByte", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, byte.class)
                .intercept(new PrimitiveFieldSetterByteCode(targetClass, fields, byte.class))
                .defineMethod("setShort", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, short.class)
                .intercept(new PrimitiveFieldSetterByteCode(targetClass, fields, short.class))
                .defineMethod("setInt", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, int.class)
                .intercept(new PrimitiveFieldSetterByteCode(targetClass, fields, int.class))
                .defineMethod("setLong", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, long.class)
                .intercept(new PrimitiveFieldSetterByteCode(targetClass, fields, long.class))
                .defineMethod("setFloat", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, float.class)
                .intercept(new PrimitiveFieldSetterByteCode(targetClass, fields, float.class))
                .defineMethod("setDouble", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, double.class)
                .intercept(new PrimitiveFieldSetterByteCode(targetClass, fields, double.class))
                .defineMethod("setBoolean", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, boolean.class)
                .intercept(new PrimitiveFieldSetterByteCode(targetClass, fields, boolean.class))
                .defineMethod("setChar", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, char.class)
                .intercept(new PrimitiveFieldSetterByteCode(targetClass, fields, char.class))
                // 自动计算
                .visit(new AsmVisitorWrapper.ForDeclaredMethods()
                        .writerFlags(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS)
                )
                // 生成字节码并通过 NESTMATE 定义为目标类的隐藏类
                .make()
        ) {
            bytecode = unloaded.getBytes();
        }
        try {
            MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            return privateLookup
                    .defineHiddenClass(bytecode, true, MethodHandles.Lookup.ClassOption.NESTMATE)
                    .lookupClass()
                    .asSubclass(FieldInvoker.class);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to generate FieldInvoker for " + targetClass.getName(), e);
        }
    }
}
