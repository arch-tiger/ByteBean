package com.github.archtiger.bytebean.core.bytecode.constructor;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeSkeleton;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.model.SimpleClassValue;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.core.support.utils.ClassNameUtil;

import java.lang.invoke.MethodHandles;
import java.util.List;

/**
 * 构造器访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link ConstructorInvoker} 实现类：通过索引和 tableswitch 直接调用构造器，
 * 避免反射开销，并支持参数自动拆装箱。
 * 生成类被定义为目标类的 nestmate 隐藏类，因此可访问 private 构造器。
 * 每个目标类只生成一次，缓存随目标类卸载而回收。
 * <p>
 * 字节码管线分层与 field 路径一致：类骨架与方法签名由 {@link ByteCodeSkeleton} 展开，
 * 方法体指令由各 {@link MethodBodyWriter} 实现通过 {@code ByteCodeEmitter} 发出，
 * 本类与同包写入器都不出现 ASM 类型（ASM 只存在于 {@code core.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
public final class ConstructorByteCodeInvokerGenerator {
    /**
     * 用于为目标类创建 private lookup，生成目标类的 nestmate 隐藏类。
     */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 用于记录降级原因，默认 DEBUG 级别不输出。
     */
    private static final System.Logger LOG = System.getLogger(ConstructorByteCodeInvokerGenerator.class.getName());

    /**
     * 按目标类缓存生成结果，保证同一 Class 只计算一次。
     */
    private static final SimpleClassValue<ByteCodeGenerateResult<?>> CACHE =
            new SimpleClassValue<>(ConstructorByteCodeInvokerGenerator::doGenerate);

    private ConstructorByteCodeInvokerGenerator() {
    }

    /**
     * 返回目标类唯一的构造器访问器生成结果，结果按目标类缓存。
     *
     * @param targetClass 目标类
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    @SuppressWarnings("unchecked")
    public static ByteCodeGenerateResult<Class<? extends ConstructorInvoker>> generateClass(Class<?> targetClass) {
        return (ByteCodeGenerateResult<Class<? extends ConstructorInvoker>>) CACHE.get(targetClass);
    }

    /**
     * 生成目标类对应的构造器访问器类。
     *
     * @param targetClass 目标类
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    private static ByteCodeGenerateResult<?> doGenerate(final Class<?> targetClass) {
        final List<ConstructorAccessMeta> constructors = ByteBeanMemberResolver.resolveConstructors(targetClass);
        // 无可访问构造器时生成访问器没有意义
        if (constructors.isEmpty()) {
            return ByteCodeGenerateResult.FAIL;
        }
        // tableswitch 分支和生成类体积受 JVM 字节码上限约束，超出 ByteCode 能力范围时交给 Handle 策略
        if (constructors.size() > ByteBeanConstant.CONSTRUCTOR_SHARDING_THRESHOLD_VALUE) {
            return ByteCodeGenerateResult.FAIL;
        }

        final String invokerName = ClassNameUtil.calcInvokerName(targetClass, ConstructorInvoker.class);
        return createClass(targetClass, invokerName, constructors);
    }

    /**
     * 生成 ConstructorInvoker 实现类的字节码，并定义为目标类的 nestmate 隐藏类。
     *
     * @param targetClass  目标类
     * @param invokerName  生成类的全限定名
     * @param constructors 目标类的构造器列表
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    private static ByteCodeGenerateResult<?> createClass(Class<?> targetClass,
                                                         String invokerName,
                                                         List<ConstructorAccessMeta> constructors) {
        byte[] bytecode;
        try {
            ByteCodeSkeleton skeleton = new ByteCodeSkeleton(invokerName, ConstructorInvoker.class);

            // 默认构造器：生成类需可实例化（ConstructorByteCodeInvoker 通过 newInstance 创建访问器）
            skeleton.defineDefaultConstructor();

            // Object newInstance(int index, Object... args)
            skeleton.defineMethod("newInstance", Object.class, new Class<?>[]{int.class, Object[].class},
                    new ConstructorByteCode(targetClass, constructors));
            // Object newInstance()：传入构造器列表，使无无参构造器时生成抛 IAE 的字节码
            // （对齐 JDK 原生反射，替代原 NoSuchMethodError）
            skeleton.defineMethod("newInstance", Object.class, new Class<?>[]{},
                    new ConstructorP0ByteCode(targetClass, constructors));

            bytecode = skeleton.toBytes();
        } catch (RuntimeException e) {
            // 生成期异常（如 ASM 指令校验失败）视为字节码路径失败，交由上层回退 MethodHandle 策略
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot generate ConstructorInvoker bytecode for " + targetClass.getName()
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
                            .asSubclass(ConstructorInvoker.class));
        } catch (IllegalAccessException e) {
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot define nestmate ConstructorInvoker for " + targetClass.getName()
                            + ", falling back to MethodHandle strategy", e);
            return ByteCodeGenerateResult.FAIL;
        }
    }
}
