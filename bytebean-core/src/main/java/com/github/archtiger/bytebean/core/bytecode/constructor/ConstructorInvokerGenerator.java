package com.github.archtiger.bytebean.core.bytecode.constructor;

import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import com.github.archtiger.bytebean.core.support.model.ConstructorInvokerResult;
import com.github.archtiger.bytebean.core.support.model.SimpleClassValue;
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
 * 构造器访问器生成与缓存。
 * <p>
 * 为目标类生成 {@link ConstructorInvoker} 实现：通过索引和 tableswitch 直接调用构造器，
 * 避免反射开销，并支持参数自动拆装箱。
 * 优先复用已存在的生成类，不存在时通过 ByteBuddy 动态生成。
 * 每个目标类只生成一次，缓存随目标类卸载而回收。
 *
 * @author ZIJIDELU
 */
public final class ConstructorInvokerGenerator {
    /**
     * 按目标类缓存生成结果，保证同一 Class 只生成一个构造器访问器类。
     */
    private static final SimpleClassValue<ConstructorInvokerResult> CACHE =
            new SimpleClassValue<>(ConstructorInvokerGenerator::doCreate);

    private ConstructorInvokerGenerator() {
    }

    /**
     * 收集目标类的构造器并生成访问器类。
     *
     * @param targetClass 目标类
     * @return 生成结果；构造器为空或超过阈值时返回失败结果
     */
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
            // 尚未生成预编译类，使用 ByteBuddy 动态生成。
        }

        // 步骤3: 使用 ByteBuddy 动态生成类
        final Class<? extends ConstructorInvoker> invokerClass = generateClass(targetClass, invokerName, constructors);

        return ConstructorInvokerResult.success(invokerClass, Collections.unmodifiableList(constructors));
    }

    /**
     * 返回目标类对应的生成结果，同一目标类始终返回同一份结果。
     *
     * @param targetClass 目标类
     * @return 构造器访问器生成结果
     */
    public static ConstructorInvokerResult generate(Class<?> targetClass) {
        return CACHE.get(targetClass);
    }

    /**
     * 使用 ByteBuddy 生成 ConstructorInvoker 实现类。
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名
     * @param constructors 目标类的构造器列表
     * @return 生成的 ConstructorInvoker 实现类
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
