package com.github.archtiger.bytebean.core.bytecode.field;

import com.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.support.model.BytecodeGenerateResult;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.model.SimpleClassValue;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.core.support.utils.ClassNameUtil;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.description.modifier.TypeManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.jar.asm.ClassWriter;

import java.lang.invoke.MethodHandles;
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
     * 用于记录降级原因，默认 DEBUG 级别不输出。
     */
    private static final System.Logger LOG = System.getLogger(FieldByteCodeInvokerGenerator.class.getName());

    /**
     * 按目标类缓存生成结果，保证同一 Class 只计算一次。
     */
    private static final SimpleClassValue<BytecodeGenerateResult<?>> CACHE =
            new SimpleClassValue<>(FieldByteCodeInvokerGenerator::doGenerate);

    private FieldByteCodeInvokerGenerator() {
    }

    /**
     * 返回目标类唯一的字段访问器生成结果，结果按目标类缓存。
     *
     * @param targetClass 目标类
     * @return 生成结果；失败为 {@link BytecodeGenerateResult#FAIL}
     */
    @SuppressWarnings("unchecked")
    public static BytecodeGenerateResult<Class<? extends FieldInvoker>> generateClass(Class<?> targetClass) {
        return (BytecodeGenerateResult<Class<? extends FieldInvoker>>) CACHE.get(targetClass);
    }

    /**
     * 生成目标类对应的字段访问器类。
     *
     * @param targetClass 目标类
     * @return 生成结果；失败为 {@link BytecodeGenerateResult#FAIL}
     */
    private static BytecodeGenerateResult<?> doGenerate(final Class<?> targetClass) {
        // FieldInvoker 只允许访问目标类定义的字段
        final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(targetClass)
                .stream()
                .filter(e -> e.field().getDeclaringClass() == targetClass)
                .toList();

        // 无可访问字段时生成访问器没有意义
        if (fields.isEmpty()) {
            return BytecodeGenerateResult.FAIL;
        }
        // tableswitch 分支和生成类体积受 JVM 方法字节码上限约束，超出 ByteCode 能力范围时交给 Handle 策略
        if (fields.size() > ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE) {
            return BytecodeGenerateResult.FAIL;
        }

        final String invokerName = ClassNameUtil.calcInvokerName(targetClass, FieldInvoker.class);
        return createClass(targetClass, invokerName, fields);
    }

    /**
     * 使用 ByteBuddy 生成 FieldInvoker 实现类，并定义为目标类的 nestmate 隐藏类。
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名，与目标类同包
     * @param fields      目标类的字段访问元数据列表
     * @return 生成结果；失败为 {@link BytecodeGenerateResult#FAIL}
     */
    private static BytecodeGenerateResult<?> createClass(Class<?> targetClass,
                                                         String invokerName,
                                                         List<FieldAccessMeta> fields) {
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
                // 使用 FieldGetterByteCode 作为方法实现的字节码生成器
                .intercept(new FieldGetterByteCode(targetClass, fields))
                // 定义 set 方法: void set(int index, Object instance, Object value)
                .defineMethod("set", void.class, Visibility.PUBLIC)
                .withParameters(int.class, Object.class, Object.class)
                // 使用 FieldSetterByteCode 作为方法实现的字节码生成器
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
                // 生成字节码
                .make()
        ) {
            bytecode = unloaded.getBytes();
        }
        try {
            MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            // 通过 NESTMATE 定义为目标类的隐藏类，使生成类可访问目标类的 private 成员
            return BytecodeGenerateResult.success(
                    privateLookup
                            .defineHiddenClass(bytecode, true, MethodHandles.Lookup.ClassOption.NESTMATE)
                            .lookupClass()
                            .asSubclass(FieldInvoker.class));
        } catch (IllegalAccessException e) {
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot define nestmate FieldInvoker for " + targetClass.getName()
                            + ", falling back to VarHandle strategy", e);
            return BytecodeGenerateResult.FAIL;
        }
    }
}
