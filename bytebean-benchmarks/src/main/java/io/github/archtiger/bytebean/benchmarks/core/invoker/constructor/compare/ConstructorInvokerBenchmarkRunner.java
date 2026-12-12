package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import io.github.archtiger.bytebean.benchmarks.core.BenchmarkChartGenerator;

import java.io.File;

/**
 * ConstructorInvoker JMH 基准统一启动器。
 * <p>
 * 管理构造器包的性能对比基准：无参构造补充点与参数规模 10 / 100 / 200 / 250。
 * 四个规模点与字段域、方法域共用同一字段数 N（见 docs/core/性能基准/性能对照设计.md），共用同一测量口径；
 * 无参补充点承接 ReflectASM（ConstructorAccess 只支持无参构造）的五类对照，与 N 规模点分开记录。
 * constructor.degrade 下的 ConstructorInvokerDegradeScoreBenchmark 属于降级评分基准，
 * 由 core 包的 DegradeScoreBenchmarkRunner 统一管理，此处不重复登记。
 * <p>
 * 五个基准类按 JMH 默认顺序串行执行，避免多 fork 争用同一台机器的 CPU 与缓存。
 *
 * @author ByteBean Dev
 */
public final class ConstructorInvokerBenchmarkRunner {

    /** JMH 结果 csv 输出目录（相对于项目根），与 core 总 Runner 保持一致。 */
    private static final String RESULT_DIR = "bytebean-benchmarks/target/jmh-results/";

    private ConstructorInvokerBenchmarkRunner() {
    }

    /**
     * 返回构造器包性能对比基准的类名列表，供上层 runner 聚合。
     * 无参补充点在前，随后按参数规模升序排列，便于报告中相邻对照。
     *
     * @return 构造器包性能对比基准类名
     */
    public static String[] benchmarkClasses() {
        return new String[]{
                ConstructorInvokerNoArgBenchmark.class.getName(),
                ConstructorInvoker10Benchmark.class.getName(),
                ConstructorInvoker100Benchmark.class.getName(),
                ConstructorInvoker200Benchmark.class.getName(),
                ConstructorInvoker250Benchmark.class.getName()
        };
    }

    /**
     * 串行运行全部基准类。
     *
     * @param args JMH 运行参数（未使用，基准配置写在各类注解上）
     * @throws Exception 任一基准执行失败时抛出
     */
    public static void main(String[] args) throws Exception {
        final String resultDir = new File(RESULT_DIR).getAbsolutePath();
        new File(resultDir).mkdirs();

        final String[] classes = benchmarkClasses();
        final long start = System.currentTimeMillis();
        System.out.printf("[INFO] ConstructorInvokerBenchmarkRunner 启动，%d 个 benchmark 串行执行%n", classes.length);
        for (String cls : classes) {
            runOne(cls, resultDir);
        }
        System.out.printf("[INFO] ConstructorInvokerBenchmarkRunner 全部完成，耗时 %.1f s%n",
                (System.currentTimeMillis() - start) / 1000.0);

        BenchmarkChartGenerator.generate(resultDir);
    }

    /**
     * 执行单个 benchmark class 的 JMH 任务，统一封装 START / DONE / FAIL 三态输出。
     *
     * @param cls       完整类名
     * @param resultDir 结果输出目录（绝对路径）
     */
    private static void runOne(String cls, String resultDir) throws Exception {
        final String shortName = cls.substring(cls.lastIndexOf('.') + 1);
        final String csvPath = resultDir + File.separator + shortName + ".csv";
        System.out.printf("[START] %s%n", shortName);
        try {
            final long t0 = System.currentTimeMillis();
            org.openjdk.jmh.Main.main(new String[]{cls, "-o", csvPath});
            System.out.printf("[DONE]  %s  (%.1f s)  → %s%n", shortName, (System.currentTimeMillis() - t0) / 1000.0, csvPath);
        } catch (Throwable t) {
            System.out.printf("[FAIL]  %s  - %s%n", shortName, t.getMessage());
            throw t;
        }
    }
}
