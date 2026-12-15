package io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import io.github.archtiger.bytebean.benchmarks.core.BenchmarkChartGenerator;

import java.io.File;

/**
 * RawFieldInvoker JMH 基准统一启动器。
 * <p>
 * 管理字段包全部性能对比基准：
 * <ul>
 *   <li>单字段读 / 写 10 / 30 / 50 / 100（原有 PF-001）</li>
 *   <li>批量遍历全部字段 get / set 10 / 30 / 50 / 100（新增正交场景）</li>
 *   <li>Zipf 热点集中访问 10 / 30 / 50 / 100</li>
 * </ul>
 * 规模区间与构造器、方法域共用字段数 N（见 docs/core/性能基准/性能对照设计.md）；
 * 阈值附近的密集扫描由 field.degrade 下的 FieldInvokerDegradeScoreBenchmark 单独覆盖，此处不重复。
 * <p>
 * 全部基准类按 JMH 默认顺序串行执行，避免多 fork 争用同一台机器的 CPU 与缓存。
 *
 * @author ByteBean Dev
 */
public class FieldInvokerBenchmarkRunner {

    /** JMH 结果 csv 输出目录（相对于项目根），与 core 总 Runner 保持一致。 */
    private static final String RESULT_DIR = "bytebean-benchmarks/target/jmh-results/";

    /**
     * 返回字段包全部性能对比基准的类名列表，供上层 runner 聚合。
     *
     * @return 字段包分区基准与辅助基准的类名
     */
    public static String[] benchmarkClasses() {
        return new String[]{
                // 单字段场景（原有 PF-001）
                FieldInvoker10Benchmark.class.getName(),
                FieldInvoker30Benchmark.class.getName(),
                FieldInvoker50Benchmark.class.getName(),
                FieldInvoker100Benchmark.class.getName(),
                // 批量遍历全部字段场景（新增正交）
                FieldInvokerAll10Benchmark.class.getName(),
                FieldInvokerAll30Benchmark.class.getName(),
                FieldInvokerAll50Benchmark.class.getName(),
                FieldInvokerAll100Benchmark.class.getName(),
                // Zipf 热点集中场景
                FieldInvokerZipf10Benchmark.class.getName(),
                FieldInvokerZipf30Benchmark.class.getName(),
                FieldInvokerZipf50Benchmark.class.getName(),
                FieldInvokerZipf100Benchmark.class.getName()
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
        System.out.printf("[INFO] FieldInvokerBenchmarkRunner 启动，%d 个 benchmark 串行执行%n", classes.length);
        for (String cls : classes) {
            runOne(cls, resultDir);
        }
        System.out.printf("[INFO] FieldInvokerBenchmarkRunner 全部完成，耗时 %.1f s%n",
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
