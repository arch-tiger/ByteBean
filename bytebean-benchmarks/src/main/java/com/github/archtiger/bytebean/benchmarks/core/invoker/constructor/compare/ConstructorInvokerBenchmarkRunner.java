package com.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import java.io.IOException;

/**
 * ConstructorInvoker JMH 基准统一启动器。
 * <p>
 * 管理构造器包的性能对比基准（参数规模 10 / 100 / 200 / 250），与字段域、方法域共用同一字段数 N
 * （见 docs/测试规范.md 4.2.1）。四者共用同一测量口径，在此登记以便一次性对比参数规模对调用机制开销的影响。
 * constructor.degrade 下的 ConstructorInvokerDegradeScoreBenchmark 属于降级评分基准，
 * 由 core 包的 DegradeScoreBenchmarkRunner 统一管理，此处不重复登记。
 *
 * @author ByteBean Dev
 */
public final class ConstructorInvokerBenchmarkRunner {

    private ConstructorInvokerBenchmarkRunner() {
    }

    /**
     * 返回构造器包性能对比基准的类名列表，供上层 runner 聚合。
     * 按参数规模升序排列，便于报告中 10 / 100 / 200 / 250 参数结果相邻对照。
     *
     * @return 构造器包性能对比基准类名
     */
    public static String[] benchmarkClasses() {
        return new String[]{
                ConstructorInvoker10Benchmark.class.getName(),
                ConstructorInvoker100Benchmark.class.getName(),
                ConstructorInvoker200Benchmark.class.getName(),
                ConstructorInvoker250Benchmark.class.getName()
        };
    }

    /**
     * 运行构造器包性能对比基准。
     *
     * @param args JMH 运行参数（未使用，基准配置写在各类注解上）
     * @throws IOException JMH 启动失败时抛出
     */
    public static void main(String[] args) throws IOException {
        org.openjdk.jmh.Main.main(benchmarkClasses());
    }
}
