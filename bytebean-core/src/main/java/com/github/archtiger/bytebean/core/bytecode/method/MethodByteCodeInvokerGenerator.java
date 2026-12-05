package com.github.archtiger.bytebean.core.bytecode.method;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeSkeleton;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import com.github.archtiger.bytebean.core.support.model.MethodGroup;
import com.github.archtiger.bytebean.core.support.model.SimpleClassValue;
import com.github.archtiger.bytebean.core.support.utils.ClassNameUtil;

import java.lang.invoke.MethodHandles;

/**
 * 方法访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link MethodInvoker} 实现类：通过索引和 tableswitch 直接调用方法，避免反射开销。
 * 生成类被定义为目标类的 nestmate 隐藏类，因此可访问 private 方法。
 * 每个目标类只生成一次，缓存随目标类卸载而回收。
 * <p>
 * 字节码管线分层与 field / constructor 路径一致：类骨架与方法签名由 {@link ByteCodeSkeleton} 展开，
 * 方法体指令由各 {@link MethodBodyWriter} 实现通过 {@code ByteCodeEmitter} 发出，
 * 本类与同包写入器都不出现 ASM 类型（ASM 只存在于 {@code core.bytecode} 包内）。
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

    /**
     * 八种基本类型，用于展开 {@code <primitive>Invoke} 与 {@code invoke<Primitive>1} 特化方法的签名。
     */
    private static final Class<?>[] PRIMITIVE_TYPES = {
            int.class, long.class, float.class, double.class,
            boolean.class, byte.class, short.class, char.class
    };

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
     * 生成 MethodInvoker 实现类的字节码，并定义为目标类的 nestmate 隐藏类。
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名
     * @param methodGroup 目标类的方法分组信息
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    private static ByteCodeGenerateResult<?> createClass(Class<?> targetClass, String invokerName, MethodGroup methodGroup) {
        byte[] bytecode;
        try {
            ByteCodeSkeleton skeleton = new ByteCodeSkeleton(invokerName, MethodInvoker.class);

            // 默认构造器：生成类需可实例化（MethodByteCodeInvoker 通过 newInstance 创建访问器）
            skeleton.defineDefaultConstructor();

            // Object invoke(int index, Object instance, Object... arguments)
            skeleton.defineMethod("invoke", Object.class, new Class<?>[]{int.class, Object.class, Object[].class},
                    new MethodByteCode(targetClass, methodGroup.methodAllList()));
            // Object invoke(int index, Object instance)
            skeleton.defineMethod("invoke", Object.class, new Class<?>[]{int.class, Object.class},
                    new MethodP0ByteCode(targetClass, methodGroup.method0List()));
            // Object invoke1(int index, Object instance, Object arg1)
            skeleton.defineMethod("invoke1", Object.class, new Class<?>[]{int.class, Object.class, Object.class},
                    new MethodP1ByteCode(targetClass, methodGroup.method1List()));
            // Object invoke2(int index, Object instance, Object arg1, Object arg2)
            skeleton.defineMethod("invoke2", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class, Object.class},
                    new MethodP2ByteCode(targetClass, methodGroup.method2List()));
            // Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3)
            skeleton.defineMethod("invoke3", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class, Object.class, Object.class},
                    new MethodP3ByteCode(targetClass, methodGroup.method3List()));
            // Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4)
            skeleton.defineMethod("invoke4", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class, Object.class, Object.class, Object.class},
                    new MethodP4ByteCode(targetClass, methodGroup.method4List()));
            // Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5)
            skeleton.defineMethod("invoke5", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class, Object.class, Object.class, Object.class, Object.class},
                    new MethodP5ByteCode(targetClass, methodGroup.method5List()));

            // 八种基本类型返回值的特化入口：<primitive> <primitive>Invoke(int, Object, Object...)
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                skeleton.defineMethod(primitiveType.getName() + "Invoke", primitiveType,
                        new Class<?>[]{int.class, Object.class, Object[].class},
                        new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), primitiveType));
            }

            // 八种基本类型单参数的特化入口：Object invoke<Primitive>1(int, Object, <primitive>)
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                skeleton.defineMethod("invoke" + capitalizedName(primitiveType) + "1", Object.class,
                        new Class<?>[]{int.class, Object.class, primitiveType},
                        new MethodPrimitiveP1ByteCode(targetClass, methodGroup.method1List(), primitiveType));
            }

            bytecode = skeleton.toBytes();
        } catch (RuntimeException e) {
            // 生成期异常（如 ASM 指令校验失败）视为字节码路径失败，交由上层回退 MethodHandle 策略
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot generate MethodInvoker bytecode for " + targetClass.getName()
                            + ", falling back to MethodHandle strategy", e);
            return ByteCodeGenerateResult.FAIL;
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

    /**
     * 基本类型名转方法名后缀，如 {@code int -> Int}。
     *
     * @param primitiveType 基本类型
     * @return 首字母大写的类型名
     */
    private static String capitalizedName(Class<?> primitiveType) {
        String name = primitiveType.getName();
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
