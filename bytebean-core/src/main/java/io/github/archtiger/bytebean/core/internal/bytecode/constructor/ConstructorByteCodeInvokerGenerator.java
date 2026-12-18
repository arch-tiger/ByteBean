package io.github.archtiger.bytebean.core.internal.bytecode.constructor;

import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.RawConstructorInvoker;
import io.github.archtiger.bytebean.core.internal.support.algo.ByteCodeBudgetScore;
import io.github.archtiger.bytebean.core.internal.support.constant.ByteBeanConstant;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.core.internal.support.utils.ClassNameUtil;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Optional;

/**
 * 构造器访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link ConstructorInvoker} 实现类：通过索引和 tableswitch 直接调用构造器，
 * 避免反射开销，并支持参数自动拆装箱。
 * 两种模式：具备私有访问权时定义为目标类的 nestmate 隐藏类，可访问全部构造器；
 * 只有 public 访问权时用 core 自身的 lookup 定义为非 NESTMATE 隐藏类，只发射 public 构造器。
 * 同一目标类按模式各复用同一生成结果，缓存随目标类卸载而回收。
 * <p>
 * 字节码管线分层与 field 路径一致：类骨架与方法签名由 {@link ByteCodeSkeleton} 展开，
 * 方法体指令由各 {@link MethodBodyWriter} 实现通过 {@code ByteCodeEmitter} 发出，
 * 本类与同包写入器都不出现 ASM 类型（ASM 只存在于 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
@Internal
public final class ConstructorByteCodeInvokerGenerator {
    /**
     * 为目标类创建 private lookup，生成 nestmate 隐藏类
     */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 降级日志（DEBUG 级别）
     */
    private static final System.Logger LOG = System.getLogger(ConstructorByteCodeInvokerGenerator.class.getName());

    /**
     * 按目标类缓存生成结果，同一 Class 复用同一结果，条目随目标 Class 卸载回收
     */
    private static final ClassValue<Optional<Class<? extends RawConstructorInvoker>>> CACHE = new ClassValue<>() {
        @Override
        protected Optional<Class<? extends RawConstructorInvoker>> computeValue(Class<?> type) {
            return doGenerate(type);
        }
    };

    /**
     * public 模式生成结果缓存，与 NESTMATE 模式分开缓存，避免同一 Class 的两种模式互相顶替
     */
    private static final ClassValue<Optional<Class<? extends RawConstructorInvoker>>> PUBLIC_CACHE = new ClassValue<>() {
        @Override
        protected Optional<Class<? extends RawConstructorInvoker>> computeValue(Class<?> type) {
            return doGeneratePublic(type);
        }
    };

    private ConstructorByteCodeInvokerGenerator() {
    }

    /**
     * 返回目标类唯一的构造器访问器生成结果，结果按目标类缓存。
     *
     * @param targetClass 目标类
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    public static Optional<Class<? extends RawConstructorInvoker>> generateClass(Class<?> targetClass) {
        return CACHE.get(targetClass);
    }

    /**
     * 返回目标类 public 模式的构造器访问器生成结果，结果按目标类缓存。
     * <p>
     * 生成类以 core 自身的 lookup 定义为非 NESTMATE 隐藏类，落在生成器所在包，
     * 只引用目标类的 public 构造器。
     *
     * @param targetClass 目标类
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    public static Optional<Class<? extends RawConstructorInvoker>> generatePublicClass(Class<?> targetClass) {
        return PUBLIC_CACHE.get(targetClass);
    }

    /**
     * 返回当前访问能力下可调用的构造器列表。
     * <p>
     * 聚合层的索引分配与 public 模式生成、参数个数表都必须使用本入口，保证三者同源。
     *
     * @param targetClass 目标类
     * @return 按解析顺序排列的可调用构造器列表
     */
    public static List<ConstructorAccessMeta> usableConstructors(Class<?> targetClass) {
        return ByteBeanMemberResolver.resolveConstructors(targetClass)
                .stream()
                .filter(meta -> AccessCapability.isUsable(meta.constructor()))
                .toList();
    }

    /**
     * 生成目标类对应的构造器访问器类。
     *
     * @param targetClass 目标类
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    private static Optional<Class<? extends RawConstructorInvoker>> doGenerate(final Class<?> targetClass) {
        return generate(targetClass, ByteBeanMemberResolver.resolveConstructors(targetClass),
                ClassNameUtil.calcInvokerName(targetClass, ConstructorInvoker.class), true);
    }

    /**
     * 生成 public 模式的构造器访问器类，只发射当前访问能力下可调用的构造器。
     *
     * @param targetClass 目标类
     * @return 生成结果；无可调用构造器、超出预算或生成失败时为空 Optional
     */
    private static Optional<Class<? extends RawConstructorInvoker>> doGeneratePublic(final Class<?> targetClass) {
        // 生成类落在 core 模块，core 未读取目标模块时符号引用无法解析，交给句柄回退
        if (!AccessCapability.canReference(targetClass)) {
            return Optional.empty();
        }
        return generate(targetClass, usableConstructors(targetClass),
                ClassNameUtil.calcPublicInvokerName(
                        ConstructorByteCodeInvokerGenerator.class, targetClass, ConstructorInvoker.class), false);
    }

    private static Optional<Class<? extends RawConstructorInvoker>> generate(Class<?> targetClass,
                                                                            List<ConstructorAccessMeta> constructors,
                                                                            String invokerName,
                                                                            boolean nestmate) {
        // 无可访问构造器时生成访问器没有意义
        if (constructors.isEmpty()) {
            return Optional.empty();
        }

        // 通过体积预算评分判断是否适合走 ByteCode 路径：
        // 估算构造器访问器最宽分派方法体（newInstance 全量 tableswitch）的字节码体积，
        // 与 JVM 65535×0.9 预算对比得到 score；score 超过性能交叉点阈值即主动降级 MethodHandle，
        // 避免大方法体无法被 JIT 编译而退化为解释执行（阈值来源见 ByteBeanConstant）。
        if (ByteCodeBudgetScore.constructorByteCodeBudgetScore(
                constructors.size(), totalParamCount(constructors))
                > ByteBeanConstant.CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD) {
            return Optional.empty();
        }

        return createClass(targetClass, invokerName, constructors, nestmate);
    }

    /**
     * 生成 ConstructorInvoker 实现类的字节码并定义隐藏类。
     *
     * @param targetClass  目标类
     * @param invokerName  生成类的全限定名，必须与定义所用 lookup 的宿主类同包
     * @param constructors 参与生成的构造器列表
     * @param nestmate     true 定义为目标类的 nestmate（可访问 private 成员），false 用 core 自身 lookup 定义
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    private static Optional<Class<? extends RawConstructorInvoker>> createClass(Class<?> targetClass,
                                                                             String invokerName,
                                                                             List<ConstructorAccessMeta> constructors,
                                                                             boolean nestmate) {
        byte[] bytecode;
        try {
            ByteCodeSkeleton skeleton = new ByteCodeSkeleton(invokerName, Object.class, RawConstructorInvoker.class);

            skeleton.defineDefaultConstructor();

            // 索引分派兜底经私有静态异常工厂构造；N=1 直接路径无兜底分支，不生成工厂
            if (constructors.size() > 1) {
                skeleton.defineInvalidIndexFactory();
            }

            final Constructor<?> noArgConstructor = constructors.stream()
                    .map(ConstructorAccessMeta::constructor)
                    .filter(constructor -> constructor.getParameterCount() == 0)
                    .findFirst()
                    .orElse(null);

            // Object newInstance(int, Object...)：动态分片
            ConstructorSharding.defineNewInstance(skeleton, targetClass, constructors);
            // Object newInstance()
            skeleton.defineMethod(
                    "newInstance",
                    Object.class, new Class<?>[]{},
                    new ConstructorP0ByteCode(targetClass, noArgConstructor)
            );

            bytecode = skeleton.toBytes();
        } catch (RuntimeException | LinkageError e) {
            // 生成期异常（如 ASM 指令校验失败、链接错误）视为字节码路径失败，交由上层回退 MethodHandle 策略
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot generate ConstructorInvoker bytecode for " + targetClass.getName()
                            + ", falling back to MethodHandle strategy", e);
            return Optional.empty();
        }
        try {
            // NESTMATE 模式：定义为目标类的 nestmate 隐藏类，生成类可访问目标类的 private 成员
            final MethodHandles.Lookup defineLookup = nestmate
                    ? MethodHandles.privateLookupIn(targetClass, LOOKUP)
                    : LOOKUP;
            final MethodHandles.Lookup defined = nestmate
                    ? defineLookup.defineHiddenClass(bytecode, true, MethodHandles.Lookup.ClassOption.NESTMATE)
                    : defineLookup.defineHiddenClass(bytecode, true);
            return Optional.of(defined.lookupClass().asSubclass(RawConstructorInvoker.class));
        } catch (IllegalAccessException | LinkageError e) {
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot define " + (nestmate ? "nestmate" : "public") + " ConstructorInvoker for "
                            + targetClass.getName() + ", falling back to MethodHandle strategy", e);
            return Optional.empty();
        }
    }

    /**
     * 计算构造器列表的总参数数（Σ 每构造器参数数），供体积预算评分算法消费。
     *
     * @param constructors 构造器列表，非空
     * @return 所有构造器的参数数量之和
     */
    private static int totalParamCount(List<ConstructorAccessMeta> constructors) {
        int total = 0;
        for (ConstructorAccessMeta meta : constructors) {
            total += meta.constructor().getParameterCount();
        }
        return total;
    }
}
