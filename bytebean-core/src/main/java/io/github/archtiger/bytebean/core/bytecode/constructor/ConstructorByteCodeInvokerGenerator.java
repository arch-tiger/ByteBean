package io.github.archtiger.bytebean.core.bytecode.constructor;

import io.github.archtiger.bytebean.core.support.Internal;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.RawConstructorInvoker;
import io.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore;
import io.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import io.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import io.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.support.utils.ClassNameUtil;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 构造器访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link ConstructorInvoker} 实现类：通过索引和 tableswitch 直接调用构造器，
 * 避免反射开销，并支持参数自动拆装箱。
 * 生成类被定义为目标类的 nestmate 隐藏类，因此可访问 private 构造器。
 * 同一目标类复用同一生成结果，缓存随目标类卸载而回收。
 * <p>
 * 字节码管线分层与 field 路径一致：类骨架与方法签名由 {@link ByteCodeSkeleton} 展开，
 * 方法体指令由各 {@link MethodBodyWriter} 实现通过 {@code ByteCodeEmitter} 发出，
 * 本类与同包写入器都不出现 ASM 类型（ASM 只存在于 {@code core.bytecode} 包内）。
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
    private static final ClassValue<ByteCodeGenerateResult<?>> CACHE = new ClassValue<>() {
        @Override
        protected ByteCodeGenerateResult<?> computeValue(Class<?> type) {
            return doGenerate(type);
        }
    };

    private ConstructorByteCodeInvokerGenerator() {
    }

    /**
     * 返回目标类唯一的构造器访问器生成结果，结果按目标类缓存。
     *
     * @param targetClass 目标类
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    @SuppressWarnings("unchecked")
    public static ByteCodeGenerateResult<Class<? extends RawConstructorInvoker>> generateClass(Class<?> targetClass) {
        return (ByteCodeGenerateResult<Class<? extends RawConstructorInvoker>>) CACHE.get(targetClass);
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

        // 通过体积预算评分判断是否适合走 ByteCode 路径：
        // 估算构造器访问器最宽分派方法体（newInstance 全量 tableswitch）的字节码体积，
        // 与 JVM 65535×0.9 预算对比得到 score；score 超过性能交叉点阈值即主动降级 MethodHandle，
        // 避免大方法体无法被 JIT 编译而退化为解释执行（阈值来源见 ByteBeanConstant）。
        if (ByteCodeBudgetScore.constructorByteCodeBudgetScore(
                constructors.size(), totalParamCount(constructors))
                > ByteBeanConstant.CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD) {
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
            return ByteCodeGenerateResult.FAIL;
        }
        try {
            MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            // 通过 NESTMATE 定义为目标类的隐藏类，使生成类可访问目标类的 private 成员
            return ByteCodeGenerateResult.success(
                    privateLookup
                            .defineHiddenClass(bytecode, true, MethodHandles.Lookup.ClassOption.NESTMATE)
                            .lookupClass()
                            .asSubclass(RawConstructorInvoker.class));
        } catch (IllegalAccessException | LinkageError e) {
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot define nestmate ConstructorInvoker for " + targetClass.getName()
                            + ", falling back to MethodHandle strategy", e);
            return ByteCodeGenerateResult.FAIL;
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
