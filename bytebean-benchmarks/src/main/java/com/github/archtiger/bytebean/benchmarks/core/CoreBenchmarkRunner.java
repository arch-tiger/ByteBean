package com.github.archtiger.bytebean.benchmarks.core;

import com.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare.ConstructorInvokerBenchmarkRunner;
import com.github.archtiger.bytebean.benchmarks.core.invoker.field.compare.FieldInvokerBenchmarkRunner;
import com.github.archtiger.bytebean.benchmarks.core.invoker.method.compare.MethodInvokerBenchmarkRunner;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * core 模块 JMH 基准总启动器。
 * <p>
 * 聚合 invoker 下三个领域 compare 子包的 runner（field / method / constructor）与拐点评分 runner，
 * 一次启动 core 模块全部基准。基准按「领域 → 功能」分包：性能对比在 compare 子包，
 * ByteBean 自身策略拐点在 degrade 子包，由 DegradeScoreBenchmarkRunner 单独管理，避免两类基准混在一起。
 * <p>
 * 全部基准类并行启动——每个类独立 fork 自己的 JMH 子进程，横向对比互不干扰，
 * 并行跑可显著缩短总耗时。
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
        return classes.toArray(new String[0]);
    }

    /**
     * 并行启动 core 模块全部 JMH 基准。
     * 每个 benchmark class 独立 fork 子进程执行，横向对比互不干扰。
     *
     * @param args JMH 运行参数（未使用，基准配置写在各类注解上）
     * @throws Exception 全部基准执行完毕后，若任一子任务抛异常则重新抛出
     */
    public static void main(String[] args) throws Exception {
        // 并行跑多个 JMH Runner 需要跳过文件锁检查，每个线程独立 fork JMH 子进程做测量
        System.setProperty("jmh.ignoreLock", "true");

        // 先 resolve 成绝对路径，避免 Runner 从不同 cwd 启动时找不到结果目录
        final String resultDir = new File(RESULT_DIR).getAbsolutePath();
        new File(resultDir).mkdirs();

        final String[] classes = benchmarkClasses();
        final long start = System.currentTimeMillis();
        System.out.printf("[INFO] CoreBenchmarkRunner 启动，%d 个 benchmark 并行执行%n", classes.length);

        // 线程数与 benchmark 类数一致，全部并行启动
        final ExecutorService executor = Executors.newFixedThreadPool(classes.length);
        try {
            final List<Future<Void>> futures = new ArrayList<>(classes.length);
            for (String cls : classes) {
                futures.add(executor.submit(() -> runOne(cls, resultDir)));
            }
            // 等待全部完成，任一失败会在此处抛出 ExecutionException
            for (Future<Void> future : futures) {
                future.get();
            }
            System.out.printf("[INFO] CoreBenchmarkRunner 全部完成，耗时 %.1f s%n",
                    (System.currentTimeMillis() - start) / 1000.0);

            // 全部结果落盘后生成三张领域横向对比折线图
            BenchmarkChartGenerator.generate(resultDir);
        } finally {
            executor.shutdown();
        }
    }

    /**
     * 执行单个 benchmark class 的 JMH 任务。
     * 统一封装 START / DONE / FAIL 三态输出，控制台持续有进度反馈。
     * 返回类型为 Void，使 lambda 匹配 ExecutorService.submit(Callable) 重载，得到 Future<Void>。
     *
     * @param cls      完整类名
     * @param resultDir 结果输出目录（绝对路径）
     * @return null
     */
    private static Void runOne(String cls, String resultDir) throws Exception {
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
        return null;
    }
}
