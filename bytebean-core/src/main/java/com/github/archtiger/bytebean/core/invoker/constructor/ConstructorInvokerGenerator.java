package com.github.archtiger.bytebean.core.invoker.constructor;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.github.archtiger.bytebean.core.bytecode.constructor.ConstructorByteCode;
import com.github.archtiger.bytebean.core.bytecode.constructor.ConstructorP0ByteCode;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.invoker.ConstructorInvoker;
import com.github.archtiger.bytebean.core.support.model.ConstructorInvokerResult;
import com.github.archtiger.bytebean.core.support.utils.ByteBeanMemberUtil;
import com.github.archtiger.bytebean.core.support.utils.ClassNameUtil;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.description.modifier.TypeManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.jar.asm.ClassWriter;

import java.lang.reflect.Constructor;
import java.util.Collections;
import java.util.List;

/**
 * 构造器访问生成器
 * <p>
 * 为目标类生成一个能够通过索引访问所有构造器的辅助类。
 * 使用字节码的 tableswitch 指令实现高效的构造器调用，避免反射开销。
 * 支持自动拆装箱功能。
 * </p>
 *
 * @author ZIJIDELU
 * @since 2026/1/11 21:44
 */
public final class ConstructorInvokerGenerator {
    /**
     * Class 键与生成结果值均使用弱引用，避免缓存阻止类卸载。
     */
    private static final LoadingCache<Class<?>, ConstructorInvokerResult> CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build(ConstructorInvokerGenerator::doCreate);

    private ConstructorInvokerGenerator() {
    }

    private static ConstructorInvokerResult doCreate(final Class<?> targetClass) {

        // 步骤1: 收集目标类的所有可访问的构造器
        final List<Constructor<?>> constructors = ByteBeanMemberUtil.getConstructors(targetClass);

        // 检查构造器数量是否超过阈值
        if (constructors.size() > ByteBeanConstant.CONSTRUCTOR_SHARDING_THRESHOLD_VALUE) {
            return ConstructorInvokerResult.fail();
        }

        // 检查构造器列表是否为空
        if (constructors.isEmpty()) {
            return ConstructorInvokerResult.fail();
        }

        // 步骤2: 构造生成类的全限定名
        final String invokerName = ClassNameUtil.calcInvokerName(targetClass, ConstructorInvoker.class);
        try {
            final Class<?> aClass = Class.forName(invokerName, false, targetClass.getClassLoader())
                    .asSubclass(ConstructorInvoker.class);
            return ConstructorInvokerResult.success((Class<? extends ConstructorInvoker>) aClass, Collections.unmodifiableList(constructors));
        } catch (ClassNotFoundException e) {
            // Class not generated yet, continue with ByteBuddy generation.
        }

        // 步骤3: 使用 ByteBuddy 动态生成类
        final Class<? extends ConstructorInvoker> invokerClass = generateClass(targetClass, invokerName, constructors);

        return ConstructorInvokerResult.success(invokerClass, Collections.unmodifiableList(constructors));
    }

    /**
     * 为目标类生成 ConstructorAccess 接口的实现类
     *
     * @param targetClass 目标类
     * @return 生成的 ConstructorAccess 实现类
     */
    public static ConstructorInvokerResult generate(Class<?> targetClass) {
        return CACHE.get(targetClass);
    }

    /**
     * 使用 ByteBuddy 生成 ConstructorAccess 接口的实现类
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名
     * @param constructors 目标类的构造器列表
     * @return 生成的 ConstructorAccess 实现类
     */
    private static Class<? extends ConstructorInvoker> generateClass(Class<?> targetClass,
                                                                     String invokerName,
                                                                     List<Constructor<?>> constructors) {
        return new ByteBuddy()
                .subclass(Object.class)
                .implement(ConstructorInvoker.class)
                .modifiers(Visibility.PUBLIC, TypeManifestation.FINAL)
                // 设置生成类的名称
                .name(invokerName)
                // 定义 newInstance 方法: Object newInstance(int index, Object... args)
                .defineMethod("newInstance", Object.class, Visibility.PUBLIC)
                .withParameters(int.class, Object[].class)
                // 使用 ConstructorAccessImpl 作为方法实现的字节码生成器
                .intercept(new ConstructorByteCode(targetClass, constructors))
                // 定义 newInstance 方法: Object newInstance()
                .defineMethod("newInstance", Object.class, Visibility.PUBLIC)
                // 使用 ConstructorAccessImpl 作为方法实现的字节码生成器
                .intercept(new ConstructorP0ByteCode(targetClass))
                // 自动计算
                .visit(new AsmVisitorWrapper.ForDeclaredMethods()
                        .writerFlags(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS)
                )
                // 生成字节码
                .make()
                .load(targetClass.getClassLoader(), ClassLoadingStrategy.Default.INJECTION)
                .getLoaded()
                .asSubclass(ConstructorInvoker.class);
    }
}
