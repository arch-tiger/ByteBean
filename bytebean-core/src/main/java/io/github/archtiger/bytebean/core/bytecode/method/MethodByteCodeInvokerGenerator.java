package io.github.archtiger.bytebean.core.bytecode.method;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import io.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore;
import io.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import io.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.support.model.SimpleClassValue;
import io.github.archtiger.bytebean.core.support.utils.ClassNameUtil;

import java.lang.invoke.MethodHandles;
import java.util.List;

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
     * 为目标类创建 private lookup，生成 nestmate 隐藏类
     */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 降级日志（DEBUG 级别）
     */
    private static final System.Logger LOG = System.getLogger(MethodByteCodeInvokerGenerator.class.getName());

    /**
     * 按目标类缓存生成结果，同一 Class 只计算一次
     */
    private static final SimpleClassValue<ByteCodeGenerateResult<?>> CACHE =
            new SimpleClassValue<>(MethodByteCodeInvokerGenerator::doGenerate);

    /**
     * 八种基本类型，用于展开特化方法签名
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

        // 通过体积预算评分判断是否适合走 ByteCode 路径：
        // 估算方法访问器最宽分派方法体的字节码体积，与 JVM 65535×0.9 预算对比得到 score；
        // score 超过性能交叉点阈值即主动降级 MethodHandle，避免「分支 × 参数」推高体积后
        // 大方法体无法被 JIT 编译而退化为解释执行（阈值来源见 ByteBeanConstant）。
        final List<MethodIdentify> allMethods = methodGroup.methodAllList();
        if (ByteCodeBudgetScore.methodByteCodeBudgetScore(
                allMethods.size(), totalParamCount(allMethods))
                > ByteBeanConstant.METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD) {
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

            skeleton.defineDefaultConstructor();

            // 各兜底分支共用这一个私有静态异常工厂，调用点只留 7 字节
            skeleton.defineInvalidIndexFactory();

            // Object invoke(int, Object, Object...)
            skeleton.defineMethod("invoke", Object.class, new Class<?>[]{int.class, Object.class, Object[].class},
                    new MethodByteCode(targetClass, methodGroup.methodAllList()));
            // Object invoke(int, Object)
            if (MethodSharding.shouldShard(methodGroup.method0List().size())) {
                MethodSharding.defineP0(skeleton, targetClass, methodGroup.method0List());
            } else {
                skeleton.defineMethod("invoke", Object.class, new Class<?>[]{int.class, Object.class},
                        new MethodP0ByteCode(targetClass, methodGroup.method0List()));
            }
            // Object invoke1(int, Object, Object)
            MethodSharding.defineP1(skeleton, targetClass, methodGroup.method1List());
            // Object invoke2(int, Object, Object, Object)
            skeleton.defineMethod("invoke2", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class, Object.class},
                    new MethodP2ByteCode(targetClass, firstLocalIndex(methodGroup.method2List()),
                            methodGroup.method2List()));
            // Object invoke3(int, Object, Object, Object, Object)
            skeleton.defineMethod("invoke3", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class, Object.class, Object.class},
                    new MethodP3ByteCode(targetClass, firstLocalIndex(methodGroup.method3List()),
                            methodGroup.method3List()));
            // Object invoke4(int, Object, Object, Object, Object, Object)
            skeleton.defineMethod("invoke4", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class, Object.class, Object.class, Object.class},
                    new MethodP4ByteCode(targetClass, firstLocalIndex(methodGroup.method4List()),
                            methodGroup.method4List()));
            // Object invoke5(int, Object, Object, Object, Object, Object, Object)
            skeleton.defineMethod("invoke5", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class, Object.class, Object.class, Object.class, Object.class},
                    new MethodP5ByteCode(targetClass, firstLocalIndex(methodGroup.method5List()),
                            methodGroup.method5List()));

            // 八种基本类型返回值特化：<primitive> <primitive>Invoke(int, Object, Object...)
            // 传全量方法列表，写入器按 MethodGroup 排序扫描该返回类型的连续段，直接以原局部索引分派
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                skeleton.defineMethod(primitiveType.getName() + "Invoke", primitiveType,
                        new Class<?>[]{int.class, Object.class, Object[].class},
                        new PrimitiveMethodByteCode(targetClass, methodGroup.methodAllList(), primitiveType));
            }

            // 八种基本类型单参数特化：Object invoke<Primitive>1(int, Object, <primitive>)
            // 只传该参数类型的方法；分派直接使用声明类局部索引，low 为该连续段首索引
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                List<MethodIdentify> typedMethods = methodGroup.method1List().stream()
                        .filter(id -> id.access().method().getParameterTypes()[0] == primitiveType)
                        .toList();
                skeleton.defineMethod("invoke" + capitalizedName(primitiveType) + "1", Object.class,
                        new Class<?>[]{int.class, Object.class, primitiveType},
                        new MethodPrimitiveP1ByteCode(targetClass, firstLocalIndex(typedMethods),
                                typedMethods, primitiveType));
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
     * 返回列表首个方法的声明类局部索引，供特化入口的 tableswitch 下界使用；空列表返回 0。
     */
    private static int firstLocalIndex(List<MethodIdentify> methods) {
        return methods.isEmpty() ? 0 : methods.get(0).index();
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

    /**
     * 计算方法列表的总参数数（Σ 每方法参数数），供体积预算评分算法消费。
     *
     * @param methods 方法列表，非空
     * @return 所有方法的参数数量之和
     */
    private static int totalParamCount(List<MethodIdentify> methods) {
        int total = 0;
        for (MethodIdentify id : methods) {
            total += id.access().method().getParameterCount();
        }
        return total;
    }
}
