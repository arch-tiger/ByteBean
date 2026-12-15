package io.github.archtiger.bytebean.benchmarks.core.accessor;

import io.github.archtiger.bytebean.benchmarks.core.BenchmarkChartGenerator;

import java.io.File;

/**
 * 聚合层受控对照基准启动器。
 * <p>
 * 管理两类基准：索引查询（`PF-010`）与访问器构造（`PF-011`）。两者都只测同一条实现路径的形态差，
 * 不纳入外部库横向对照；全部基准类按 JMH 默认顺序串行执行。
 *
 * @author ByteBean Dev
 */
public class AccessorBenchmarkRunner {

    /** JMH 结果 csv 输出目录（相对于项目根），与 core 总 Runner 保持一致。 */
    private static final String RESULT_DIR = "bytebean-benchmarks/target/jmh-results/";

    /**
     * 返回聚合层受控对照基准的类名列表，供上层 runner 聚合。
     *
     * @return 聚合层基准类名
     */
    public static String[] benchmarkClasses() {
        return new String[]{
                AccessorIndexLookupBenchmark.class.getName(),
                AccessorStartupBenchmark.class.getName()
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
        System.out.printf("[INFO] AccessorBenchmarkRunner 启动，%d 个 benchmark 串行执行%n", classes.length);
        for (String cls : classes) {
            runOne(cls, resultDir);
        }
        System.out.printf("[INFO] AccessorBenchmarkRunner 全部完成，耗时 %.1f s%n",
                (System.currentTimeMillis() - start) / 1000.0);

        BenchmarkChartGenerator.generate(resultDir);
    }

    /**
     * 执行单个 benchmark class 的 JMH 任务，统一封装 START / DONE 输出。
     *
     * @param cls       完整类名
     * @param resultDir 结果输出目录（绝对路径）
     */
    private static void runOne(String cls, String resultDir) throws Exception {
        final String shortName = cls.substring(cls.lastIndexOf('.') + 1);
        final String csvPath = resultDir + File.separator + shortName + ".csv";
        System.out.printf("[START] %s%n", shortName);
        final long t0 = System.currentTimeMillis();
        org.openjdk.jmh.Main.main(new String[]{cls, "-o", csvPath});
        System.out.printf("[DONE]  %s  (%.1f s)  → %s%n", shortName, (System.currentTimeMillis() - t0) / 1000.0, csvPath);
    }
}
