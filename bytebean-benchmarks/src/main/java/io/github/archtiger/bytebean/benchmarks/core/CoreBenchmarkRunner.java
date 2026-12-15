package io.github.archtiger.bytebean.benchmarks.core;

import io.github.archtiger.bytebean.benchmarks.core.accessor.AccessorBenchmarkRunner;
import io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare.ConstructorInvokerBenchmarkRunner;
import io.github.archtiger.bytebean.benchmarks.core.invoker.field.compare.FieldInvokerBenchmarkRunner;
import io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare.MethodInvokerBenchmarkRunner;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * core 模块 JMH 基准总启动器。
 * <p>
 * 聚合 invoker 下三个领域 compare 子包的 runner（field / method / constructor）与聚合层受控对照 runner（accessor），
 * 一次启动 core 模块的 API 层基准。机制层 raw 与策略拐点 degrade 分别由对应入口独立运行；
 * degrade 基准由 DegradeScoreBenchmarkRunner 管理，避免两类基准混在一起。
 * <p>
 * 全部基准类按 JMH 默认顺序串行执行，避免多 fork 争用同一台机器的 CPU 与缓存。
 *
 * @author ByteBean Dev
 */
public final class CoreBenchmarkRunner {

    /** JMH 结果 csv 输出目录（相对于项目根）。 */
    private static final String RESULT_DIR = "bytebean-benchmarks/target/jmh-results/";

    private CoreBenchmarkRunner() {
    }

    /**
     * 返回 core 模块全部基准的类名列表，供上层 runner 聚合。
     *
     * @return core 模块全部 JMH 基准类名
     */
    public static String[] benchmarkClasses() {
        // 聚合各领域 compare runner 与 degrade runner，基准类名只在其所属功能子包 runner 中维护
        final List<String> classes = new ArrayList<>();
        classes.addAll(Arrays.asList(FieldInvokerBenchmarkRunner.benchmarkClasses()));
        classes.addAll(Arrays.asList(MethodInvokerBenchmarkRunner.benchmarkClasses()));
        classes.addAll(Arrays.asList(ConstructorInvokerBenchmarkRunner.benchmarkClasses()));
        classes.addAll(Arrays.asList(AccessorBenchmarkRunner.benchmarkClasses()));
        return classes.toArray(new String[0]);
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
        System.out.printf("[INFO] CoreBenchmarkRunner 启动，%d 个 benchmark 串行执行%n", classes.length);
        for (String cls : classes) {
            runOne(cls, resultDir);
        }
        System.out.printf("[INFO] CoreBenchmarkRunner 全部完成，耗时 %.1f s%n",
                (System.currentTimeMillis() - start) / 1000.0);

        BenchmarkChartGenerator.generate(resultDir);
    }

    /**
     * 执行单个 benchmark class 的 JMH 任务。
     * 统一封装 START / DONE / FAIL 三态输出，控制台持续有进度反馈。
     *
     * @param cls      完整类名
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
