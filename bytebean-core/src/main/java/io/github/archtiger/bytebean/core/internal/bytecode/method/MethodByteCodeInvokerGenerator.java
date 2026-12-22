package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import io.github.archtiger.bytebean.core.internal.support.algo.ByteCodeBudgetScore;
import io.github.archtiger.bytebean.core.internal.support.constant.ByteBeanConstant;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.core.internal.support.utils.ClassNameUtil;

import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.Optional;

/**
 * 方法访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link MethodInvoker} 实现类：通过索引和 tableswitch 直接调用方法，避免反射开销。
 * 两种模式：具备私有访问权时定义为目标类的 nestmate 隐藏类，可访问全部实例方法；
 * 只有 public 访问权时用 core 自身的 lookup 定义为非 NESTMATE 隐藏类，只发射 public 可调用方法。
 * 同一目标类按模式各复用同一生成结果，缓存随目标类卸载而回收。
 * <p>
 * 字节码管线分层与 field / constructor 路径一致：类骨架与方法签名由 {@link ByteCodeSkeleton} 展开，
 * 方法体指令由各 {@link MethodBodyWriter} 实现通过 {@code ByteCodeEmitter} 发出，
 * 本类与同包写入器都不出现 ASM 类型（ASM 只存在于 {@code core.internal.bytecode} 包内）。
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
     * 按目标类缓存生成结果，同一 Class 复用同一结果，条目随目标 Class 卸载回收
     */
    private static final ClassValue<Optional<Class<? extends RawMethodInvoker>>> CACHE = new ClassValue<>() {
        @Override
        protected Optional<Class<? extends RawMethodInvoker>> computeValue(Class<?> type) {
            return doGenerate(type);
        }
    };

    /**
     * public 模式生成结果缓存，与 NESTMATE 模式分开缓存，避免同一 Class 的两种模式互相顶替
     */
    private static final ClassValue<Optional<Class<? extends RawMethodInvoker>>> PUBLIC_CACHE = new ClassValue<>() {
        @Override
        protected Optional<Class<? extends RawMethodInvoker>> computeValue(Class<?> type) {
            return doGeneratePublic(type);
        }
    };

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
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    public static Optional<Class<? extends RawMethodInvoker>> generateClass(Class<?> targetClass) {
        return CACHE.get(targetClass);
    }

    /**
     * 返回目标类 public 模式的方法访问器生成结果，结果按目标类缓存。
     * <p>
     * 生成类以 core 自身的 lookup 定义为非 NESTMATE 隐藏类，落在生成器所在包，
     * 只引用目标类的 public 成员，故成员清单已按 {@code isUsable} 裁剪。
     *
     * @param targetClass 声明类
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    public static Optional<Class<? extends RawMethodInvoker>> generatePublicClass(Class<?> targetClass) {
        return PUBLIC_CACHE.get(targetClass);
    }

    /**
     * 生成声明类对应的方法访问器类。
     *
     * @param targetClass 声明类，仅处理其自身声明的方法
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    private static Optional<Class<? extends RawMethodInvoker>> doGenerate(final Class<?> targetClass) {
        // 基础 invoker 只处理 targetClass 自己声明的方法：直接取该类的局部视图（按声明类缓存）。
        return generate(targetClass, MethodGroup.localOf(targetClass),
                ClassNameUtil.calcInvokerName(targetClass, MethodInvoker.class), true);
    }

    /**
     * 生成 public 模式的方法访问器类，只发射当前访问能力下可调用的方法。
     * <p>
     * 成员源与聚合层局部索引映射同源：同样取 {@link MethodGroup#usableLocalOf(Class)}，
     * 因此局部索引与统一索引的映射不会错位。
     *
     * @param targetClass 声明类
     * @return 生成结果；无可调用方法、超出预算或生成失败时为空 Optional
     */
    private static Optional<Class<? extends RawMethodInvoker>> doGeneratePublic(final Class<?> targetClass) {
        // 生成类落在 core 模块，core 未读取目标模块时符号引用无法解析，交给句柄回退
        if (!AccessCapability.canReference(targetClass)) {
            return Optional.empty();
        }
        return generate(targetClass, MethodGroup.usableLocalOf(targetClass),
                ClassNameUtil.calcPublicInvokerName(
                        MethodByteCodeInvokerGenerator.class, targetClass, MethodInvoker.class), false);
    }

    private static Optional<Class<? extends RawMethodInvoker>> generate(Class<?> targetClass,
                                                                       MethodGroup methodGroup,
                                                                       String invokerName,
                                                                       boolean nestmate) {
        // 无可访问方法时生成访问器没有意义
        if (!methodGroup.ok()) {
            return Optional.empty();
        }

        // 通过体积预算评分判断是否适合走 ByteCode 路径：
        // 估算方法访问器最宽分派方法体的字节码体积，与 JVM 65535×0.9 预算对比得到 score；
        // score 超过性能交叉点阈值即主动降级 MethodHandle，避免「分支 × 参数」推高体积后
        // 大方法体无法被 JIT 编译而退化为解释执行（阈值来源见 ByteBeanConstant）。
        final List<MethodIdentify> allMethods = methodGroup.methodAllList();
        if (ByteCodeBudgetScore.methodByteCodeBudgetScore(
                allMethods.size(), totalParamCount(allMethods))
                > ByteBeanConstant.METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD) {
            return Optional.empty();
        }

        return createClass(targetClass, invokerName, methodGroup, nestmate);
    }

    /**
     * 生成 MethodInvoker 实现类的字节码并定义隐藏类。
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名，必须与定义所用 lookup 的宿主类同包
     * @param methodGroup 参与生成的方法分组
     * @param nestmate    true 定义为目标类的 nestmate（可访问 private 成员），false 用 core 自身 lookup 定义
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    private static Optional<Class<? extends RawMethodInvoker>> createClass(Class<?> targetClass,
                                                                        String invokerName,
                                                                        MethodGroup methodGroup,
                                                                        boolean nestmate) {
        byte[] bytecode;
        try {
            ByteCodeSkeleton skeleton = new ByteCodeSkeleton(invokerName,
                    Object.class, RawMethodInvoker.class);

            skeleton.defineDefaultConstructor();

            // 各兜底分支共用这一个私有静态异常工厂，调用点只留 7 字节
            skeleton.defineInvalidIndexFactory();

            // Object invoke(int, Object, Object...)
            MethodSharding.defineGeneral(skeleton, targetClass, methodGroup.methodAllList());
            // Object invoke(int, Object)
            MethodSharding.defineP0(skeleton, targetClass, methodGroup.method0List());
            // Object invoke1(int, Object, Object)
            MethodSharding.defineP1(skeleton, targetClass, methodGroup.method1List());
            // 八种基本类型零参定长入口：<primitive> <primitive>Invoke(int, Object)
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                MethodSharding.definePrimitiveP0(skeleton, targetClass,
                        methodGroup.method0List(), primitiveType);
            }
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
        } catch (RuntimeException | LinkageError e) {
            // 生成期异常（如 ASM 指令校验失败、链接错误）视为字节码路径失败，交由上层回退 MethodHandle 策略
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot generate MethodInvoker bytecode for " + targetClass.getName()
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
            return Optional.of(defined.lookupClass().asSubclass(RawMethodInvoker.class));
        } catch (IllegalAccessException | LinkageError e) {
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot define " + (nestmate ? "nestmate" : "public") + " MethodInvoker for "
                            + targetClass.getName() + ", falling back to MethodHandle strategy", e);
            return Optional.empty();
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
