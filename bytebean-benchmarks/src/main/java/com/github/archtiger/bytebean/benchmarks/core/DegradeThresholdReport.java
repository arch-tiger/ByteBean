package com.github.archtiger.bytebean.benchmarks.core;

import com.github.archtiger.bytebean.core.FieldAccessors;
import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.core.ConstructorAccessors;
import com.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import com.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import com.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.description.modifier.FieldManifestation;
import net.bytebuddy.description.modifier.MethodManifestation;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.StubMethod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * 降级阈值快速验证脚本。
 * <p>
 * 用 ByteBuddy 运行时动态生成不同规模的实体类（字段 / 方法 / 构造器），
 * 逐项测试：
 * <ol>
 *   <li>字节码路径能否生成成功（null = 已降级）</li>
 *   <li>字节码路径 vs 回退路径的首次初始化耗时</li>
 *   <li>聚合层 Accessors 的单次调用平均耗时</li>
 * </ol>
 * 直接运行 {@link #main(String[])} 即可输出三张单维阈值汇总表
 * 与两张体积预算评分矩阵表（方法 / 构造器）。
 * <p>
 * 体积预算评分算法（ByteCode Budget Score）以「成员数量 + 参数数量」为入参，
 * 估算生成类最宽分派方法体相对 JVM 65535 字节上限的占用率 score，
 * 用于在生成字节码之前主动判定是否适合走 ByteCode 路径；
 * 矩阵表通过（数量 × 参数）组合实测成败与算法预测对照，验证判定边界的准确性。
 * <p>
 * 本脚本不走 JMH，单次运行约 10~20 秒，适合快速探测阈值是否合理。
 * 如需精确纳秒级数据，仍应使用 benchmarks 模块的 JMH 基准。
 *
 * @author ByteBean Dev
 */
public final class DegradeThresholdReport {

    /** 字段规模探测点：阈值 500 两侧密集打点。 */
    private static final int[] FIELD_SCALES = {100, 300, 400, 450, 480, 500, 510, 520, 550, 600, 800, 1000};

    /** 方法规模探测点：阈值 400 两侧密集打点。 */
    private static final int[] METHOD_SCALES = {100, 300, 350, 380, 400, 410, 420, 450, 500, 600};

    /** 构造器规模探测点：阈值 20 两侧密打，精确锁定 ASM 体积硬边界。 */
    private static final int[] CONSTRUCTOR_SCALES = {10, 15, 17, 18, 19, 20, 21, 22};

    /** 调用性能测试的迭代次数（预热 10000 次 + 实测 100000 次）。 */
    private static final int WARMUP_ITERATIONS = 10_000;
    private static final int MEASURE_ITERATIONS = 100_000;

    /** 各类型的 ByteBuddy 生成器，按目标规模惰性创建类。 */
    private final ByteBuddy byteBuddy = new ByteBuddy();
    private final List<Class<?>> generatedClasses = new ArrayList<>();

    /**
     * 动态生成类的全局自增序号：拼进类名尾部，
     * 避免单维表与矩阵表生成同规格类时 ByteBuddy INJECTION 重复注入已加载类。
     */
    private static final java.util.concurrent.atomic.AtomicInteger GEN_SEQ = new java.util.concurrent.atomic.AtomicInteger();

    // 测试实体类的类名前缀，避免与其他类冲突
    private static final String FIELD_CLASS_PREFIX = "com.github.archtiger.bytebean.benchmarks.gen.FieldGen";
    private static final String METHOD_CLASS_PREFIX = "com.github.archtiger.bytebean.benchmarks.gen.MethodGen";
    private static final String CONSTRUCTOR_CLASS_PREFIX = "com.github.archtiger.bytebean.benchmarks.gen.ConstructorGen";

    // =============================================================================================
    // 体积预算评分算法（ByteCode Budget Score）
    // =============================================================================================
    //
    // 算法目标：以「成员数量」与「参数数量」两个维度为入参，得出一个无量纲评分 score，
    // 用于在生成字节码之前判定是否适合走 ByteCode 路径（score ≤ 1.0 适合，> 1.0 降级 Handle 路径）。
    //
    // 物理模型：方法 / 构造器访问器中体积最大的分派方法体（invoke / newInstance 全量分派）由三部分构成：
    //   1. tableswitch 指令开关表：固定头 + 每分支 4 字节 offset 表项；
    //   2. 每个成员分支的基础指令：装载实例、发起调用、处理返回值（构造器还含 new/dup 与参数数量校验块）；
    //   3. 每个参数的取参指令序列：aload 数组 + pushInt 下标 + aaload + checkcast + 拆箱调用。
    // 因此估算体积 = 尾部兜底 + (开关表项 + 分支基础) × 成员数 + 每参数成本 × 总参数数，
    // 「数量 × 参数」通过「分支 × 宽度」的乘积结构自然耦合：少量多参与多量少参都会推高评分。
    //
    // 硬约束依据：JVM ClassFile 规范中 code_length 为 u2，单方法体上限 65535 字节；
    // 超限时 ASM 在收尾阶段抛出 "Method code too large!"，core 只能被动降级并浪费一次完整生成。
    // 评分以 65535 × SAFETY_FACTOR 作为预算，把被动降级提前为主动判定。

    /** JVM 单方法体字节码上限（ClassFile 规范 code_length 为 u2）。 */
    private static final int JVM_METHOD_CODE_LIMIT = 65_535;

    /**
     * 安全系数：吸收估算常量与真实指令序列的偏差
     * （如 primitive 返回值装箱 +3 字节/分支、接口方法 invokeinterface +2 字节/分支），
     * 避免 score ≈ 1.0 的组合在临界处失败。
     */
    private static final double SAFETY_FACTOR = 0.9;

    /** 字节码体积预算（字节）= JVM 上限 × 安全系数，score 的分母。 */
    private static final int CODE_SIZE_BUDGET_BYTES = (int) (JVM_METHOD_CODE_LIMIT * SAFETY_FACTOR);

    /** tableswitch 每个分支的 offset 表项宽度（4 字节）。 */
    private static final int SWITCH_PER_MEMBER_BYTES = 4;

    /**
     * 每个参数的取参指令成本，按 primitive 上界建模：aload_3(1) + pushInt(2) + aaload(1)
     * + checkcast(3) + 拆箱调用(3) = 10 字节。
     * <p>
     * 实测校准：引用类型参数仅走 checkcast（7 字节/参数），primitive 参数多一次拆箱调用（10 字节）。
     * 算法按 10 字节上界估算，保证对任意参数类型组合（7~10 字节）都不会低估体积。
     * <p>
     * 唯一的低估来源：参数下标 &gt; 127 时 pushInt 用 SIPUSH（3 字节），每参数低估 1 字节；
     * 受 JVM 单方法 254 参数上限约束，低估总量 ≤ 约 2850 字节，
     * 被安全系数余量（65535 - 58981 = 6554 字节）完全覆盖，安全区判定仍然健全。
     */
    private static final int PARAM_COST_BYTES = 10;

    /**
     * 方法侧尾部开销：前置强转(7) + tableswitch 指令头(16) + default 分支异常兜底(≈30) = 53 字节。
     * 由实测边界回归校准（估算体积 ≈ 真实体积，偏差 &lt; 1%）。
     */
    private static final int METHOD_TAIL_BYTES = 53;

    /**
     * 方法侧每分支基础指令：aload 实例(2) + invokevirtual(3) + void 返回压 null(1) + areturn(1) = 7 字节。
     * primitive 返回值的装箱 +3 由安全系数吸收。由实测边界回归校准。
     */
    private static final int METHOD_MEMBER_BASE_BYTES = 7;

    /**
     * 构造器侧尾部开销：iload 索引(1) + tableswitch 指令头(16) + default 分支异常兜底(≈30) = 47 字节。
     */
    private static final int CONSTRUCTOR_TAIL_BYTES = 47;

    /**
     * 构造器侧每分支基础指令：new(3) + dup(1) + 参数数量校验块(14) + invokespecial(3) + areturn(1) = 22 字节。
     * 无参构造器无校验块（真实 8 字节），本常量按有参上界取值，方向保守。
     */
    private static final int CONSTRUCTOR_MEMBER_BASE_BYTES = 22;

    private DegradeThresholdReport() {
    }

    // =============================================================================================
    // 体积预算评分：估算与判定
    // =============================================================================================

    /**
     * 估算方法访问器最宽分派方法体（{@code invoke(int, Object, Object...)} 全量分派）的字节码体积。
     *
     * @param methodCount     方法数量
     * @param totalParamCount 所有方法的参数个数总和（Σ 每方法参数数）
     * @return 估算的方法体字节数
     */
    public static long estimateMethodCodeBytes(int methodCount, int totalParamCount) {
        return METHOD_TAIL_BYTES
                + (SWITCH_PER_MEMBER_BYTES + METHOD_MEMBER_BASE_BYTES) * (long) methodCount
                + PARAM_COST_BYTES * (long) totalParamCount;
    }

    /**
     * 估算构造器访问器最宽分派方法体（{@code newInstance(int, Object...)} 全量分派）的字节码体积。
     *
     * @param constructorCount 构造器数量
     * @param totalParamCount  所有构造器的参数个数总和（Σ 每构造器参数数）
     * @return 估算的方法体字节数
     */
    public static long estimateConstructorCodeBytes(int constructorCount, int totalParamCount) {
        return CONSTRUCTOR_TAIL_BYTES
                + (SWITCH_PER_MEMBER_BYTES + CONSTRUCTOR_MEMBER_BASE_BYTES) * (long) constructorCount
                + PARAM_COST_BYTES * (long) totalParamCount;
    }

    /**
     * 计算方法维度的字节码体积预算评分。
     * <p>
     * score = 估算体积 / 体积预算。判定规则：{@code score ≤ 1.0} 适合走 ByteCode 路径，
     * {@code score > 1.0} 表示生成类的方法体必然超出 JVM 上限，应主动降级 MethodHandle 路径。
     *
     * @param methodCount     方法数量
     * @param totalParamCount 所有方法的参数个数总和
     * @return 体积预算评分；≤ 1.0 适合字节码，> 1.0 必须降级
     */
    public static double methodBudgetScore(int methodCount, int totalParamCount) {
        return (double) estimateMethodCodeBytes(methodCount, totalParamCount) / CODE_SIZE_BUDGET_BYTES;
    }

    /**
     * 计算构造器维度的字节码体积预算评分。
     * <p>
     * 判定规则与方法维度一致：{@code score ≤ 1.0} 适合走 ByteCode 路径，{@code score > 1.0} 应主动降级。
     *
     * @param constructorCount 构造器数量
     * @param totalParamCount  所有构造器的参数个数总和
     * @return 体积预算评分；≤ 1.0 适合字节码，> 1.0 必须降级
     */
    public static double constructorBudgetScore(int constructorCount, int totalParamCount) {
        return (double) estimateConstructorCodeBytes(constructorCount, totalParamCount) / CODE_SIZE_BUDGET_BYTES;
    }

    // =============================================================================================
    // 动态类生成
    // =============================================================================================

    /**
     * 生成拥有 N 个 public Integer 字段的实体类。
     * <p>
     * 字段名从 {@code field0} 到 {@code field(N-1)}。
     *
     * @param size 字段数量
     * @return 新生成的 Class 对象
     */
    private Class<?> generateFieldClass(int size) {
        String className = FIELD_CLASS_PREFIX + size;
        DynamicType.Unloaded<?> unloaded = byteBuddy.subclass(Object.class)
                .name(className)
                .make();
        Class<?> clazz = unloaded.load(getClass().getClassLoader())
                .getLoaded();

        // ByteBuddy subclass 继承 Object，需要把目标字段直接写到新类上
        // 但 ByteBuddy 的 make() 不自动添加字段，我们用 Unsafe 方式动态添加
        // 更简单的方式：用 ByteBuddy 的 defineField 逐个声明
        // 但 ByteBuddy.defineField 在 subclass 模式下会正确加到目标类上
        // 这里改用 ByteBuddy 的 DSL 方式
        return generateFieldClassV2(size);
    }

    /**
     * 用 ByteBuddy DSL 逐个 defineField 生成字段实体类。
     *
     * @param size 字段数量
     * @return 新生成的 Class 对象
     */
    private Class<?> generateFieldClassV2(int size) {
        String className = FIELD_CLASS_PREFIX + size + "$" + GEN_SEQ.incrementAndGet();

        DynamicType.Builder<?> builder = byteBuddy.subclass(Object.class)
                .name(className);

        // 显式声明 FieldManifestation.PLAIN，避免 ByteBuddy 默认把字段标记为 synthetic
        // 被 ByteBeanMemberResolver.shouldSkipField() 过滤掉
        for (int i = 0; i < size; i++) {
            builder = builder.defineField("field" + i, Integer.class,
                    FieldManifestation.PLAIN, Visibility.PUBLIC);
        }

        Class<?> clazz = builder.make()
                // INJECTION：直接注入到当前 ClassLoader，不创建新的，确保在同一 unnamed module
                .load(getClass().getClassLoader(), ClassLoadingStrategy.Default.INJECTION)
                .getLoaded();

        generatedClasses.add(clazz);
        return clazz;
    }

    /**
     * 生成拥有 N 个 public 无参 void 方法的实体类。
     * <p>
     * 方法名从 {@code do0()} 到 {@code do(N-1)}，方法体为空。
     *
     * @param size 方法数量
     * @return 新生成的 Class 对象
     */
    private Class<?> generateMethodClass(int size) {
        return generateMethodClass(size, 0);
    }

    /**
     * 生成拥有 N 个 public void 方法的实体类，每个方法带 paramCount 个 int（primitive）参数。
     * <p>
     * 方法名从 {@code do0()} 到 {@code do(N-1)}，方法体为空；
     * 参数统一为 int，取参路径走 checkcast + 拆箱调用（10 字节/参数），
     * 是体积预算评分模型中每参数成本的上界场景——验证算法按最坏情况建模。
     * 参数数量超过 5 时 MethodGroup 仅将其归入全量分派组（invoke / primInvoke），与真实场景一致。
     *
     * @param size       方法数量
     * @param paramCount 每个方法的参数个数（0 表示无参）
     * @return 新生成的 Class 对象
     */
    private Class<?> generateMethodClass(int size, int paramCount) {
        // 类名带参数规模与序号后缀，确保全局唯一
        String className = METHOD_CLASS_PREFIX + size + "P" + paramCount + "$" + GEN_SEQ.incrementAndGet();

        DynamicType.Builder<?> builder = byteBuddy.subclass(Object.class)
                .name(className);

        // 显式声明 MethodManifestation.PLAIN，避免被 resolver 过滤
        for (int i = 0; i < size; i++) {
            // 参数类型数组每次循环重建，避免共享可变状态
            Class<?>[] paramTypes = new Class<?>[paramCount];
            java.util.Arrays.fill(paramTypes, int.class);
            builder = builder.defineMethod("do" + i, void.class,
                    MethodManifestation.PLAIN, Visibility.PUBLIC)
                    .withParameters(paramTypes)
                    .intercept(StubMethod.INSTANCE);
        }

        Class<?> clazz = builder.make()
                .load(getClass().getClassLoader(), ClassLoadingStrategy.Default.INJECTION)
                .getLoaded();

        generatedClasses.add(clazz);
        return clazz;
    }

    /**
     * 生成拥有 N 个 public 单参构造器的实体类（兼容入口，签名唯一性靠参数类型轮换）。
     *
     * @param size 构造器数量
     * @return 新生成的 Class 对象
     */
    private Class<?> generateConstructorClass(int size) {
        return generateConstructorClass(size, 1);
    }

    /**
     * 生成拥有 N 个 public 构造器的实体类，每个构造器带 paramCount 个参数。
     * <p>
     * 构造器体为空（直接 super()）。签名唯一性策略：第 i 个构造器的首参从类型池
     * 轮换取值（池大小 24，因此 size 不得超过 24），其余参数固定为 int
     * （primitive 上界场景，对应评分模型的每参数 10 字节成本）；
     * 首参类型不同即可保证整个签名唯一。
     *
     * @param size       构造器数量（≤ 24，受签名唯一性类型池大小约束）
     * @param paramCount 每个构造器的参数个数（≥ 1；无参构造器签名仅允许一个，无法构成矩阵）
     * @return 新生成的 Class 对象
     */
    private Class<?> generateConstructorClass(int size, int paramCount) {
        if (size > 24) {
            throw new IllegalArgumentException("构造器数量不得超过签名唯一性类型池大小 24: " + size);
        }
        // 类名带参数规模与序号后缀，确保全局唯一
        String className = CONSTRUCTOR_CLASS_PREFIX + size + "P" + paramCount + "$" + GEN_SEQ.incrementAndGet();

        DynamicType.Builder<?> builder = byteBuddy.subclass(Object.class)
                .name(className);

        // 参数类型池 + 包装，确保每轮都有唯一签名
        // 用包装类避免自动拆装箱混淆：同一个原始类型 vs 包装类会产生不同签名
        Class<?>[] paramTypePool = {
                int.class, long.class, float.class, double.class,
                boolean.class, byte.class, short.class, char.class,
                String.class, Integer.class, Long.class, Float.class,
                Double.class, Boolean.class, Byte.class, Short.class,
                Character.class, Object.class, CharSequence.class, StringBuilder.class,
                java.util.List.class, java.util.Map.class, java.util.Set.class, java.util.Collection.class
        };

        for (int i = 0; i < size; i++) {
            // 首参轮换池类型保证签名唯一，其余参数固定 int（primitive 上界场景，
            // 与评分模型的每参数 10 字节成本对应：checkcast + 拆箱调用）
            Class<?>[] paramTypes = new Class<?>[paramCount];
            paramTypes[0] = paramTypePool[i % paramTypePool.length];
            java.util.Arrays.fill(paramTypes, 1, paramCount, int.class);
            // 构造器必须有 invokespecial super() 调用，否则 JVM 拒绝
            // 用 MethodCall.invoke(Object.class.getDeclaredConstructor()) 生成空体构造器
            try {
                builder = builder.defineConstructor(Visibility.PUBLIC)
                        .withParameters(paramTypes)
                        .intercept(net.bytebuddy.implementation.MethodCall
                                .invoke(Object.class.getDeclaredConstructor()));
            } catch (NoSuchMethodException e) {
                throw new RuntimeException(e);
            }
        }

        Class<?> clazz = builder.make()
                .load(getClass().getClassLoader(), ClassLoadingStrategy.Default.INJECTION)
                .getLoaded();

        generatedClasses.add(clazz);
        return clazz;
    }

    // =============================================================================================
    // 性能测量辅助
    // =============================================================================================

    /**
     * 清空所有 ByteBean 静态缓存，确保下一次调用是「冷启动」。
     * <p>
     * 通过反射访问 Caffeine Cache 实例并 invalidateAll。
     */
    private static void clearAllCaches() {
        // FieldAccessors.FIELD_ACCESSORS_CACHE
        try {
            Field f = Class.forName("com.github.archtiger.bytebean.core.FieldAccessors")
                    .getDeclaredField("FIELD_ACCESSORS_CACHE");
            f.setAccessible(true);
            Object cache = f.get(null);
            cache.getClass().getMethod("invalidateAll").invoke(cache);
        } catch (Exception ignored) {
        }
        // MethodAccessors.METHOD_ACCESSORS_CACHE
        try {
            Field f = Class.forName("com.github.archtiger.bytebean.core.MethodAccessors")
                    .getDeclaredField("METHOD_ACCESSORS_CACHE");
            f.setAccessible(true);
            Object cache = f.get(null);
            cache.getClass().getMethod("invalidateAll").invoke(cache);
        } catch (Exception ignored) {
        }
        // ConstructorAccessors.CONSTRUCTOR_ACCESSORS_CACHE
        try {
            Field f = Class.forName("com.github.archtiger.bytebean.core.ConstructorAccessors")
                    .getDeclaredField("CONSTRUCTOR_ACCESSORS_CACHE");
            f.setAccessible(true);
            Object cache = f.get(null);
            cache.getClass().getMethod("invalidateAll").invoke(cache);
        } catch (Exception ignored) {
        }
        // SimpleClassValue 缓存按目标类索引，无法全局清空但下次传入新类就是冷启动
    }

    /**
     * 测某段代码的执行耗时（纳秒）。
     *
     * @param runnable 被测代码
     * @return 纳秒耗时
     */
    private static long measureNanos(Runnable runnable) {
        long start = System.nanoTime();
        runnable.run();
        return System.nanoTime() - start;
    }

    /**
     * 预热 + 实测单次调用平均耗时（纳秒）。
     *
     * @param warmupIter  预热次数
     * @param measureIter 实测次数
     * @param body        被测单次调用逻辑
     * @return 平均纳秒/次
     */
    private static double measureCallNanos(int warmupIter, int measureIter, Runnable body) {
        // 预热
        for (int i = 0; i < warmupIter; i++) {
            body.run();
        }
        // 实测
        long total = measureNanos(() -> {
            for (int i = 0; i < measureIter; i++) {
                body.run();
            }
        });
        return (double) total / measureIter;
    }

    // =============================================================================================
    // 字段测试
    // =============================================================================================

    /**
     * 执行字段维度的完整测试并打印表格。
     */
    private void testFields() throws Exception {
        System.out.println("═══ 字段降级阈值验证 ═══");
        System.out.printf("当前硬编码阈值：FIELD_SHARDING_THRESHOLD_VALUE = %d%n%n",
                ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE);

        // 表头
        System.out.printf("%-8s │ %-12s │ %-12s │ %-12s │ %-12s │ %-14s │ %s%n",
                "规模", "字节码成功?", "字节码初始化(ms)", "VarHandle初始化(ms)",
                "聚合层路径", "调用耗时(ns/次)", "是否降级");
        System.out.println("─────────┼──────────────┼─────────────────┼─────────────────┼──────────────┼─────────────────┼────────────");

        for (int size : FIELD_SCALES) {
            Class<?> entityClass = generateFieldClassV2(size);

            // 1. 字节码路径能否生成
            clearAllCaches();
            long byteCodeInitNs = measureNanos(() -> {
                FieldByteCodeInvoker invoker = FieldByteCodeInvoker.of(entityClass);
                // 访问器创建后 ByteCodeSkeleton 已完成字节码生成
            });
            FieldByteCodeInvoker byteCodeInvoker = FieldByteCodeInvoker.of(entityClass);
            boolean byteCodeOk = byteCodeInvoker != null;

            // 2. VarHandle 路径初始化耗时
            clearAllCaches();
            long varHandleInitNs = measureNanos(() -> {
                FieldVarHandleInvoker.of(entityClass);
            });

            // 3. 聚合层选择了哪条路径
            clearAllCaches();
            FieldAccessors accessors = FieldAccessors.of(entityClass);
            // 聚合层内部通过 invokerFor 创建了 invoker，我们无法直接拿到类型，
            // 但可以通过 FieldByteCodeInvoker.of() 是否成功来间接判断

            // 4. 调用耗时（取索引 0 的 field0 做 get）
            Object instance = entityClass.getDeclaredConstructor().newInstance();
            int targetIndex = 0;
            double callNanos = measureCallNanos(WARMUP_ITERATIONS, MEASURE_ITERATIONS,
                    () -> accessors.get(targetIndex, instance));

            // 打印行
            String path = byteCodeOk ? "ByteCode" : "VarHandle(Fallback)";
            String degraded = byteCodeOk ? "否" : "是 ↓";
            System.out.printf("%-8d │ %-12s │ %-15.3f │ %-15.3f │ %-12s │ %-14.1f │ %s%n",
                    size,
                    byteCodeOk ? "✓ YES" : "✗ NO",
                    byteCodeInitNs / 1_000_000.0,
                    varHandleInitNs / 1_000_000.0,
                    path,
                    callNanos,
                    degraded);
        }
        System.out.println();
    }

    // =============================================================================================
    // 方法测试
    // =============================================================================================

    /**
     * 执行方法维度的完整测试并打印表格。
     */
    private void testMethods() throws Exception {
        System.out.println("═══ 方法降级阈值验证 ═══");
        System.out.printf("当前硬编码阈值：METHOD_SHARDING_THRESHOLD_VALUE = %d%n%n",
                ByteBeanConstant.METHOD_SHARDING_THRESHOLD_VALUE);

        System.out.printf("%-8s │ %-12s │ %-12s │ %-12s │ %-12s │ %-14s │ %s%n",
                "规模", "字节码成功?", "字节码初始化(ms)", "MethodHandle初始化(ms)",
                "聚合层路径", "调用耗时(ns/次)", "是否降级");
        System.out.println("─────────┼──────────────┼─────────────────┼─────────────────┼──────────────┼─────────────────┼────────────");

        for (int size : METHOD_SCALES) {
            Class<?> entityClass = generateMethodClass(size);

            // 1. 字节码路径能否生成
            clearAllCaches();
            long byteCodeInitNs = measureNanos(() -> {
                MethodByteCodeInvoker.of(entityClass);
            });
            MethodByteCodeInvoker byteCodeInvoker = MethodByteCodeInvoker.of(entityClass);
            boolean byteCodeOk = byteCodeInvoker != null;

            // 2. MethodHandle 路径初始化耗时
            clearAllCaches();
            long handleInitNs = measureNanos(() -> {
                MethodHandleInvoker.of(entityClass);
            });

            // 3. 聚合层测试
            clearAllCaches();
            MethodAccessors accessors = MethodAccessors.of(entityClass);

            // 4. 调用耗时（取 do0 做 invoke）
            Object instance = entityClass.getDeclaredConstructor().newInstance();
            int targetIndex = 0;
            double callNanos = measureCallNanos(WARMUP_ITERATIONS, MEASURE_ITERATIONS,
                    () -> accessors.invoke(targetIndex, instance));

            String path = byteCodeOk ? "ByteCode" : "MethodHandle(Fallback)";
            String degraded = byteCodeOk ? "否" : "是 ↓";
            System.out.printf("%-8d │ %-12s │ %-15.3f │ %-15.3f │ %-12s │ %-14.1f │ %s%n",
                    size,
                    byteCodeOk ? "✓ YES" : "✗ NO",
                    byteCodeInitNs / 1_000_000.0,
                    handleInitNs / 1_000_000.0,
                    path,
                    callNanos,
                    degraded);
        }
        System.out.println();
    }

    // =============================================================================================
    // 构造器测试
    // =============================================================================================

    /**
     * 执行构造器维度的完整测试并打印表格。
     */
    private void testConstructors() throws Exception {
        System.out.println("═══ 构造器降级阈值验证 ═══");
        System.out.printf("当前硬编码阈值：CONSTRUCTOR_SHARDING_THRESHOLD_VALUE = %d%n%n",
                ByteBeanConstant.CONSTRUCTOR_SHARDING_THRESHOLD_VALUE);

        System.out.printf("%-8s │ %-12s │ %-12s │ %-12s │ %-12s │ %-14s │ %s%n",
                "规模", "字节码成功?", "字节码初始化(ms)", "MethodHandle初始化(ms)",
                "聚合层路径", "实例化耗时(ns/次)", "是否降级");
        System.out.println("─────────┼──────────────┼─────────────────┼─────────────────┼──────────────┼─────────────────┼────────────");

        for (int size : CONSTRUCTOR_SCALES) {
            Class<?> entityClass = generateConstructorClass(size);

            // 1. 字节码路径能否生成
            clearAllCaches();
            long byteCodeInitNs = measureNanos(() -> {
                ConstructorByteCodeInvoker.of(entityClass);
            });
            ConstructorByteCodeInvoker byteCodeInvoker = ConstructorByteCodeInvoker.of(entityClass);
            boolean byteCodeOk = byteCodeInvoker != null;

            // 2. MethodHandle 路径初始化耗时
            clearAllCaches();
            long handleInitNs = measureNanos(() -> {
                ConstructorHandleInvoker.of(entityClass);
            });

            // 3. 聚合层测试
            clearAllCaches();
            ConstructorAccessors accessors = ConstructorAccessors.of(entityClass);

            // 4. 实例化耗时（取第一个构造器，int 参数传 42）
            Object[] args = {42};
            double callNanos = measureCallNanos(WARMUP_ITERATIONS, MEASURE_ITERATIONS,
                    () -> accessors.newInstance(0, args));

            String path = byteCodeOk ? "ByteCode" : "MethodHandle(Fallback)";
            String degraded = byteCodeOk ? "否" : "是 ↓";
            System.out.printf("%-8d │ %-12s │ %-15.3f │ %-15.3f │ %-12s │ %-14.1f │ %s%n",
                    size,
                    byteCodeOk ? "✓ YES" : "✗ NO",
                    byteCodeInitNs / 1_000_000.0,
                    handleInitNs / 1_000_000.0,
                    path,
                    callNanos,
                    degraded);
        }
        System.out.println();
    }

    // =============================================================================================
    // 体积预算评分矩阵验证
    // =============================================================================================

    /**
     * 方法维度评分矩阵：按（方法数 × 每方法参数数）组合实测成败，对照算法预测。
     * <p>
     * 估算刻意取指令序列上界，真实体积 = 估算 - 余量（下标 0~5 参数用 ICONST 比建模少 1 字节/个，
     * 每方法最多省 6 字节；另加尾部对齐余量）。组合点按三个区段验证算法判定：
     * <ol>
     *   <li>安全区（score ≤ 1.0，估算体积 ≤ 预算）：估算为上界且预算低于 JVM 上限，
     *       预测适合字节码则实测必须成功——这是评分算法作为主动降级依据的健全性保证；</li>
     *   <li>临界区（score &gt; 1.0，估算体积扣除余量后未超 65535）：预测保守降级，
     *       实测成功 = 降级保守（真实体积未到硬限），实测失败 = 降级必要，两者均不算判定失误；</li>
     *   <li>必失败区（估算体积扣除余量后仍 &gt; 65535）：预测降级，实测必须失败。</li>
     * </ol>
     */
    private void testMethodBudgetMatrix() throws Exception {
        System.out.println("═══ 方法体积预算评分矩阵 ═══");
        System.out.printf("预算 = 65535 × %.1f = %d 字节；score ≤ 1.0 → 适合字节码；score > 1.0 → 算法主动降级%n%n",
                SAFETY_FACTOR, CODE_SIZE_BUDGET_BYTES);

        System.out.printf("%-10s │ %-14s │ %-12s │ %-14s │ %-8s │ %-10s │ %-10s │ %-6s │ %s%n",
                "方法数N", "每方法参数K", "总参数", "估算体积(B)", "score", "预测", "实测", "吻合", "ByteCode初始化(ms)");
        System.out.println("────────────┼────────────────┼───────────────┼────────────────┼──────────┼────────────┼────────────┼─────────┼─────────────────");

        // 组合矩阵：每组 {方法数N, 每方法参数K}，按安全区 / 临界区 / 必失败区三段取点。
        // 参数为 primitive int（每参数 10 字节上界场景）；区段按「估算体积 - 上界余量」与 65535 的关系划分
        int[][] combos = {
                // 安全区：score 0.62 ~ 0.96（估算体积 ≤ 预算 58981），预测适合，实测必须成功
                {400, 8}, {200, 24}, {100, 45}, {400, 13},
                // 临界区：score > 1.0 但估算扣除余量未超 65535，预测保守降级，实测成败均合理
                {400, 14}, {50, 128}, {100, 64}, {200, 32},
                // 必失败区：估算扣除余量仍 > 65535，预测降级，实测必须失败（生成期 MethodTooLargeException 被捕获）
                {400, 16}, {100, 80}, {400, 20}, {400, 24},
        };

        for (int[] combo : combos) {
            int methodCount = combo[0];
            int paramCount = combo[1];
            int totalParams = methodCount * paramCount;

            // 算法侧：估算体积与评分
            long estimated = estimateMethodCodeBytes(methodCount, totalParams);
            double score = methodBudgetScore(methodCount, totalParams);
            boolean safeZone = score <= 1.0;
            // 估算上界余量：下标 0~5 的参数用 ICONST（9 字节，比建模的 10 字节少 1 字节，每方法最多省 6 字节），
            // 加尾部对齐余量；必失败区 = 估算体积扣除余量后仍超过 65535 硬上限（此时实测必然失败）
            long maxOverestimate = 6L * methodCount + 15;
            boolean hardFailZone = estimated - maxOverestimate > JVM_METHOD_CODE_LIMIT;

            // 实测侧：生成实体类并冷启动字节码路径
            Class<?> entityClass = generateMethodClass(methodCount, paramCount);
            clearAllCaches();
            long initNanos = measureNanos(() -> MethodByteCodeInvoker.of(entityClass));
            // 第二次调用命中 SimpleClassValue 缓存，直接拿生成结果判定成败
            boolean actualByteCode = MethodByteCodeInvoker.of(entityClass) != null;

            // 按区段判定吻合：
            // 安全区实测必须成功、必失败区实测必须失败，两者是算法判定边界的硬校验；
            // 临界区实测成败均不算失误，成败结果用于标注估算偏差方向
            String match;
            if (safeZone) {
                match = actualByteCode ? "✓" : "✗ !!";
            } else if (hardFailZone) {
                match = actualByteCode ? "✗ !!" : "✓";
            } else {
                match = "临界";
            }

            System.out.printf("%-10d │ %-14d │ %-12d │ %-14d │ %-8.3f │ %-10s │ %-10s │ %-6s │ %.3f%n",
                    methodCount, paramCount, totalParams, estimated, score,
                    safeZone ? "适合" : "降级",
                    actualByteCode ? "成功 ✓" : "降级 ✗",
                    match,
                    initNanos / 1_000_000.0);
        }

        System.out.println();
        System.out.println("解读：安全区「适合」全部实测成功 + 必失败区「降级」全部实测失败 → 算法判定边界成立；");
        System.out.println("      临界区实测成功 = 保守降级（估算为上界，真实体积未到硬限），实测失败 = 降级必要。");
        System.out.println();
    }

    /**
     * 构造器维度评分矩阵：按（构造器数 × 每构造器参数数）组合实测成败，对照算法预测。
     * <p>
     * 受 core 现有构造器数量阈值 20 与 JVM 编译器参数上限（254）双重约束，
     * 矩阵内 score 最大约 0.78，理论上体积上限在构造器域不可达——
     * 本表用于实证该结论：若实测全部成功且与预测吻合，说明构造器降级仅由数量维度驱动。
     */
    private void testConstructorBudgetMatrix() throws Exception {
        System.out.println("═══ 构造器体积预算评分矩阵 ═══");
        System.out.printf("预算 = 65535 × %.1f = %d 字节；score ≤ 1.0 → 预测适合字节码%n%n", SAFETY_FACTOR,
                CODE_SIZE_BUDGET_BYTES);

        System.out.printf("%-12s │ %-16s │ %-12s │ %-14s │ %-8s │ %-10s │ %-10s │ %-6s │ %s%n",
                "构造器数N", "每构造器参数K", "总参数", "估算体积(B)", "score", "预测", "实测", "吻合", "ByteCode初始化(ms)");
        System.out.println("──────────────┼──────────────────┼───────────────┼────────────────┼──────────┼────────────┼────────────┼─────────┼─────────────────");

        // 组合矩阵：每组 {构造器数N, 每构造器参数K}；N ≤ 19（core 阈值内）、K ≤ 240（JVM 参数上限内）。
        // 注意：ByteBuddy subclass 会自动附带一个无参默认构造器，实际构造器数 = N + 1，
        // 因此 N 最大取 19（19 + 1 = 20，不超过 core 数量阈值 20）
        int[][] combos = {
                {5, 1}, {5, 32}, {5, 128}, {5, 240},
                {10, 1}, {10, 32}, {10, 128}, {10, 240},
                {19, 1}, {19, 32}, {19, 128}, {19, 240},
        };

        for (int[] combo : combos) {
            int ctorCount = combo[0];
            int paramCount = combo[1];
            int totalParams = ctorCount * paramCount;

            // 算法侧：估算体积与评分
            long estimated = estimateConstructorCodeBytes(ctorCount, totalParams);
            double score = constructorBudgetScore(ctorCount, totalParams);
            boolean predictByteCode = score <= 1.0;

            // 实测侧：生成实体类并冷启动字节码路径
            Class<?> entityClass = generateConstructorClass(ctorCount, paramCount);
            clearAllCaches();
            long initNanos = measureNanos(() -> ConstructorByteCodeInvoker.of(entityClass));
            // 第二次调用命中 SimpleClassValue 缓存，直接拿生成结果判定成败
            boolean actualByteCode = ConstructorByteCodeInvoker.of(entityClass) != null;

            // 预测与实测一致性判定
            boolean match = predictByteCode == actualByteCode;

            System.out.printf("%-12d │ %-16d │ %-12d │ %-14d │ %-8.3f │ %-10s │ %-10s │ %-6s │ %.3f%n",
                    ctorCount, paramCount, totalParams, estimated, score,
                    predictByteCode ? "适合" : "降级",
                    actualByteCode ? "成功 ✓" : "降级 ✗",
                    match ? "✓" : "✗ !!",
                    initNanos / 1_000_000.0);
        }

        System.out.println();
        System.out.println("结论：构造器在现有数量阈值 20 内（实际 19 + ByteBuddy 附带 1 个默认构造器），");
        System.out.println("      即使 240 参数/构造器，score 也仅约 0.78，体积上限不可达 ——");
        System.out.println("      构造器降级仅由数量维度驱动，评分算法为其提供上限安全背书。");
        System.out.println();
    }

    // =============================================================================================
    // 汇总报告
    // =============================================================================================

    /**
     * 打印三张单维阈值表与两张评分矩阵表的汇总分析。
     */
    private static void printSummary() {
        System.out.println("═══ 汇总与建议 ═══");
        System.out.println("""

                说明：
                1. 字节码路径初始化耗时 = 首次调用 ByteCodeInvoker.of() 的开销（含 ASM 生成 + 隐藏类定义）
                2. 调用耗时 = 预热后 N 次 get / invoke / newInstance 的单次平均值
                3. 降级触发 = ByteCodeInvoker.of() 返回 null，聚合层自动走回退路径
                4. 阈值注释说明：tableswitch 分支和生成类体积受 JVM 方法字节码上限（65535 字节）约束

                体积预算评分算法（ByteCode Budget Score）：
                - score = 估算最宽分派方法体体积 / (65535 × 0.9)；≤ 1.0 适合字节码，> 1.0 主动降级
                - score 同时融合「成员数量」与「参数数量」两个维度（分支 × 宽度的乘积结构），
                  弥补现有单维数量阈值无法覆盖「少量多参」场景的缺陷
                - 方法矩阵「吻合」列全为 ✓ 时，说明评分算法可作为 core 层主动降级的判定依据；
                  出现 ✗ 时需按实测数据修正常量剖面（分支基础 / 每参数成本）

                建议判定维度：
                - 如果阈值 < 实测性能交叉点 → 可以提高阈值，利用字节码路径的性能优势
                - 如果阈值 > 实测性能交叉点 → 需要调低阈值，避免大量无意义的字节码生成
                - 如果构造器阈值 20 特别低 → 需要检查是 tableswitch 限制还是设计保守
                """);
    }

    // =============================================================================================
    // 入口
    // =============================================================================================

    /**
     * 程序入口，依次运行三类型验证并输出完整报告。
     *
     * @param args 命令行参数（未使用）
     * @throws Exception 类生成或反射操作失败时抛出
     */
    public static void main(String[] args) throws Exception {
        DegradeThresholdReport report = new DegradeThresholdReport();

        System.out.println("╔══════════════════════════════════════════════════════════════════════╗");
        System.out.println("║         ByteBean 降级阈值快速验证报告                                  ║");
        System.out.println("║  动态生成不同规模实体类，测试 ByteCode 路径是否能正常工作及性能差异       ║");
        System.out.println("╚══════════════════════════════════════════════════════════════════════╝");
        System.out.println();

        long totalStart = System.nanoTime();

        report.testFields();
        report.testMethods();
        report.testConstructors();

        // 体积预算评分矩阵：验证「方法数 × 参数数 → score」算法的判定准确性
        report.testMethodBudgetMatrix();
        report.testConstructorBudgetMatrix();

        long totalMs = (System.nanoTime() - totalStart) / 1_000_000;
        System.out.printf("总耗时：%d ms%n%n", totalMs);

        printSummary();
    }
}
