package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import com.github.archtiger.bytebean.core.support.model.MethodGroup;
import com.github.archtiger.bytebean.core.support.model.SimpleClassValue;
import com.github.archtiger.bytebean.core.support.utils.ClassNameUtil;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.description.modifier.MethodManifestation;
import net.bytebuddy.description.modifier.TypeManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.jar.asm.ClassWriter;

import java.lang.invoke.MethodHandles;

/**
 * 方法访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link MethodInvoker} 实现类：通过索引和 tableswitch 直接调用方法，避免反射开销。
 * 生成类被定义为目标类的 nestmate 隐藏类，因此可访问 private 方法。
 * 每个目标类只生成一次，缓存随目标类卸载而回收。
 *
 * @author ZIJIDELU
 */
public final class MethodByteCodeInvokerGenerator {
    /**
     * 用于为目标类创建 private lookup，生成目标类的 nestmate 隐藏类。
     */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 用于记录降级原因，默认 DEBUG 级别不输出。
     */
    private static final System.Logger LOG = System.getLogger(MethodByteCodeInvokerGenerator.class.getName());

    /**
     * 按目标类缓存生成结果，保证同一 Class 只计算一次。
     */
    private static final SimpleClassValue<ByteCodeGenerateResult<?>> CACHE =
            new SimpleClassValue<>(MethodByteCodeInvokerGenerator::doGenerate);

    private MethodByteCodeInvokerGenerator() {
    }

    /**
     * 返回目标类唯一的方法访问器生成结果，结果按目标类缓存。
     *
     * @param targetClass 目标类
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    @SuppressWarnings("unchecked")
    public static ByteCodeGenerateResult<Class<? extends MethodInvoker>> generateClass(Class<?> targetClass) {
        return (ByteCodeGenerateResult<Class<? extends MethodInvoker>>) CACHE.get(targetClass);
    }

    /**
     * 生成声明类对应的方法访问器类。
     *
     * @param targetClass 声明类，仅处理其自身声明的方法
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    private static ByteCodeGenerateResult<?> doGenerate(final Class<?> targetClass) {
        // 基础 invoker 只处理 targetClass 自己声明的方法：先取目标类全局视图，再丢弃非当前类方法。
        final MethodGroup methodGroup = MethodGroup.of(targetClass).filterDeclared(targetClass);
        // 无可访问方法时生成访问器没有意义
        if (!methodGroup.ok()) {
            return ByteCodeGenerateResult.FAIL;
        }
        // tableswitch 分支过多会触及 JVM 单方法 64KB 字节码上限，超出 ByteCode 能力范围时交给 Handle 策略
        if (methodGroup.methodAllList().size() > ByteBeanConstant.METHOD_SHARDING_THRESHOLD_VALUE) {
            return ByteCodeGenerateResult.FAIL;
        }

        final String invokerName = ClassNameUtil.calcInvokerName(targetClass, MethodInvoker.class);
        return createClass(targetClass, invokerName, methodGroup);
    }

    /**
     * 使用 ByteBuddy 生成 MethodInvoker 实现类，并定义为目标类的 nestmate 隐藏类。
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名
     * @param methodGroup 目标类的方法分组信息
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    private static ByteCodeGenerateResult<?> createClass(Class<?> targetClass, String invokerName, MethodGroup methodGroup) {
        byte[] bytecode;
        try (DynamicType.Unloaded<?> unloaded = new ByteBuddy()
                .subclass(Object.class)
                .implement(MethodInvoker.class)
                .modifiers(Visibility.PUBLIC, TypeManifestation.FINAL)
                .name(invokerName)
                // 定义 invoke 方法: Object invoke(int index, Object instance, Object... arguments)
                .defineMethod("invoke", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object[].class)
                .intercept(new MethodByteCode(targetClass, methodGroup.methodAllList()))
                // 定义 invoke 方法: Object invoke(int index, Object instance)
                .defineMethod("invoke", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class)
                .intercept(new MethodP0ByteCode(targetClass, methodGroup.method0List()))
                // 定义 invoke1 方法: Object invoke(int index, Object instance, Object arg0)
                .defineMethod("invoke1", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object.class)
                .intercept(new MethodP1ByteCode(targetClass, methodGroup.method1List()))
                // 定义 invoke2 方法: Object invoke(int index, Object instance, Object arg0, Object arg1)
                .defineMethod("invoke2", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object.class, Object.class)
                .intercept(new MethodP2ByteCode(targetClass, methodGroup.method2List()))
                // 定义 invoke3 方法: Object invoke(int index, Object instance, Object arg0, Object arg1, Object arg2)
                .defineMethod("invoke3", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object.class, Object.class, Object.class)
                .intercept(new MethodP3ByteCode(targetClass, methodGroup.method3List()))
                // 定义 invoke4 方法: Object invoke(int index, Object instance, Object arg0, Object arg1, Object arg2, Object arg3)
                .defineMethod("invoke4", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object.class, Object.class, Object.class, Object.class)
                .intercept(new MethodP4ByteCode(targetClass, methodGroup.method4List()))
                // 定义 invoke5 方法: Object invoke(int index, Object instance, Object arg0, Object arg1, Object arg2, Object arg3, Object arg4)
                .defineMethod("invoke5", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object.class, Object.class, Object.class, Object.class, Object.class)
                .intercept(new MethodP5ByteCode(targetClass, methodGroup.method5List()))
                // 基本类型返回方法
                .defineMethod("intInvoke", int.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object[].class)
                .intercept(new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), int.class))
                .defineMethod("longInvoke", long.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object[].class)
                .intercept(new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), long.class))
                .defineMethod("floatInvoke", float.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object[].class)
                .intercept(new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), float.class))
                .defineMethod("doubleInvoke", double.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object[].class)
                .intercept(new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), double.class))
                .defineMethod("booleanInvoke", boolean.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object[].class)
                .intercept(new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), boolean.class))
                .defineMethod("byteInvoke", byte.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object[].class)
                .intercept(new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), byte.class))
                .defineMethod("shortInvoke", short.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object[].class)
                .intercept(new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), short.class))
                .defineMethod("charInvoke", char.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, Object[].class)
                .intercept(new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), char.class))
                // 单参数基本类型方法
                .defineMethod("invokeInt1", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, int.class)
                .intercept(new MethodPrimitiveP1ByteCode(targetClass, methodGroup.method1List(), int.class))
                .defineMethod("invokeLong1", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, long.class)
                .intercept(new MethodPrimitiveP1ByteCode(targetClass, methodGroup.method1List(), long.class))
                .defineMethod("invokeFloat1", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, float.class)
                .intercept(new MethodPrimitiveP1ByteCode(targetClass, methodGroup.method1List(), float.class))
                .defineMethod("invokeDouble1", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, double.class)
                .intercept(new MethodPrimitiveP1ByteCode(targetClass, methodGroup.method1List(), double.class))
                .defineMethod("invokeBoolean1", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, boolean.class)
                .intercept(new MethodPrimitiveP1ByteCode(targetClass, methodGroup.method1List(), boolean.class))
                .defineMethod("invokeByte1", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, byte.class)
                .intercept(new MethodPrimitiveP1ByteCode(targetClass, methodGroup.method1List(), byte.class))
                .defineMethod("invokeShort1", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, short.class)
                .intercept(new MethodPrimitiveP1ByteCode(targetClass, methodGroup.method1List(), short.class))
                .defineMethod("invokeChar1", Object.class, Visibility.PUBLIC, MethodManifestation.FINAL)
                .withParameters(int.class, Object.class, char.class)
                .intercept(new MethodPrimitiveP1ByteCode(targetClass, methodGroup.method1List(), char.class))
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
            return ByteCodeGenerateResult.success(
                    privateLookup
                            .defineHiddenClass(bytecode, true, MethodHandles.Lookup.ClassOption.NESTMATE)
                            .lookupClass()
                            .asSubclass(MethodInvoker.class));
        } catch (IllegalAccessException e) {
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot define nestmate MethodInvoker for " + targetClass.getName()
                            + ", falling back to MethodHandle strategy", e);
            return ByteCodeGenerateResult.FAIL;
        }
    }
}
