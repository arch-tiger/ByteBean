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
 * 直接运行 {@link #main(String[])} 即可输出三张汇总表，
 * 每张表按规模升序列出阈值两侧的完整行为对比。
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

    // 测试实体类的类名前缀，避免与其他类冲突
    private static final String FIELD_CLASS_PREFIX = "com.github.archtiger.bytebean.benchmarks.gen.FieldGen";
    private static final String METHOD_CLASS_PREFIX = "com.github.archtiger.bytebean.benchmarks.gen.MethodGen";
    private static final String CONSTRUCTOR_CLASS_PREFIX = "com.github.archtiger.bytebean.benchmarks.gen.ConstructorGen";

    private DegradeThresholdReport() {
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
        String className = FIELD_CLASS_PREFIX + size;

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
        String className = METHOD_CLASS_PREFIX + size;

        DynamicType.Builder<?> builder = byteBuddy.subclass(Object.class)
                .name(className);

        // 显式声明 MethodManifestation.PLAIN，避免被 resolver 过滤
        for (int i = 0; i < size; i++) {
            builder = builder.defineMethod("do" + i, void.class,
                    MethodManifestation.PLAIN, Visibility.PUBLIC)
                    .intercept(StubMethod.INSTANCE);
        }

        Class<?> clazz = builder.make()
                .load(getClass().getClassLoader(), ClassLoadingStrategy.Default.INJECTION)
                .getLoaded();

        generatedClasses.add(clazz);
        return clazz;
    }

    /**
     * 生成拥有 N 个 public 单参构造器的实体类。
     * <p>
     * 每个构造器的参数类型依次轮换，确保签名唯一。
     * 构造器体为空（直接 super()）。
     *
     * @param size 构造器数量
     * @return 新生成的 Class 对象
     */
    private Class<?> generateConstructorClass(int size) {
        String className = CONSTRUCTOR_CLASS_PREFIX + size;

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
            Class<?> paramType = paramTypePool[i % paramTypePool.length];
            // 构造器必须有 invokespecial super() 调用，否则 JVM 拒绝
            // 用 MethodCall.invoke(Object.class.getDeclaredConstructor()) 生成空体构造器
            try {
                builder = builder.defineConstructor(Visibility.PUBLIC)
                        .withParameters(paramType)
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
    // 汇总报告
    // =============================================================================================

    /**
     * 打印三张表的汇总分析。
     */
    private static void printSummary() {
        System.out.println("═══ 汇总与建议 ═══");
        System.out.println("""

                说明：
                1. 字节码路径初始化耗时 = 首次调用 ByteCodeInvoker.of() 的开销（含 ASM 生成 + 隐藏类定义）
                2. 调用耗时 = 预热后 N 次 get / invoke / newInstance 的单次平均值
                3. 降级触发 = ByteCodeInvoker.of() 返回 null，聚合层自动走回退路径
                4. 阈值注释说明：tableswitch 分支和生成类体积受 JVM 方法字节码上限（65535 字节）约束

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

        long totalMs = (System.nanoTime() - totalStart) / 1_000_000;
        System.out.printf("总耗时：%d ms%n%n", totalMs);

        printSummary();
    }
}
