package com.github.archtiger.bytebean.core.bytecode.constructor;

import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.support.model.SimpleClassValue;
import com.github.archtiger.bytebean.core.support.utils.ByteBeanMemberUtil;
import com.github.archtiger.bytebean.core.support.utils.ClassNameUtil;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.description.modifier.TypeManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.jar.asm.ClassWriter;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 构造器访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link ConstructorInvoker} 实现类：通过索引和 tableswitch 直接调用构造器，
 * 避免反射开销，并支持参数自动拆装箱。
 * 每个目标类只生成一次，缓存随目标类卸载而回收。
 *
 * @author ZIJIDELU
 */
public final class ConstructorByteCodeInvokerGenerator {
    /**
     * 按目标类缓存生成的 Class，保证同一 Class 只生成一个构造器访问器类。
     */
    private static final SimpleClassValue<Class<? extends ConstructorInvoker>> CACHE =
            new SimpleClassValue<>(ConstructorByteCodeInvokerGenerator::doGenerate);

    private ConstructorByteCodeInvokerGenerator() {
    }

    /**
     * 返回目标类唯一的构造器访问器类；无法生成时返回 null，失败结果同样会被缓存。
     *
     * @param targetClass 目标类
     * @return 生成的 ConstructorInvoker 实现类，无法生成时为 null
     */
    @Nullable
    public static Class<? extends ConstructorInvoker> generateClass(Class<?> targetClass) {
        return CACHE.get(targetClass);
    }

    /**
     * 生成目标类对应的构造器访问器类。
     *
     * @param targetClass 目标类
     * @return 生成的 ConstructorInvoker 实现类，无法生成时为 null
     */
    @Nullable
    private static Class<? extends ConstructorInvoker> doGenerate(final Class<?> targetClass) {
        final List<Constructor<?>> constructors = ByteBeanMemberUtil.getConstructors(targetClass);
        // 无可访问构造器时生成访问器没有意义；返回 null 由 ClassValue 缓存，避免后续重复解析
        if (constructors.isEmpty()) {
            return null;
        }
        // tableswitch 分支和生成类体积受 JVM 字节码上限约束，超出 ByteCode 能力范围时交给 Handle 策略
        if (constructors.size() > ByteBeanConstant.CONSTRUCTOR_SHARDING_THRESHOLD_VALUE) {
            return null;
        }

        final String invokerName = ClassNameUtil.calcInvokerName(targetClass, ConstructorInvoker.class);
        return createClass(targetClass, invokerName, constructors);
    }

    /**
     * 使用 ByteBuddy 生成 ConstructorInvoker 实现类。
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名
     * @param constructors 目标类的构造器列表
     * @return 生成的 ConstructorInvoker 实现类
     */
    private static Class<? extends ConstructorInvoker> createClass(Class<?> targetClass,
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
