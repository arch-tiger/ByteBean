package com.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import java.io.IOException;

/**
 * MethodInvoker JMH 基准统一启动器。
 * <p>
 * 管理方法包全部性能对比基准：按 Bean 场景统一区间选取的 10 / 100 / 200 / 250
 * （实际方法数为字段数 N 的两倍，见 docs/测试规范.md 4.2.1），以及多参数、单方法等独立对比基准。
 * 阈值附近的密集扫描由 method.degrade 下的 MethodInvokerDegradeScoreBenchmark 单独覆盖，此处不重复。
 *
 * @author ArchTiger
 * @date 2026/1/21 21:23
 */
public class MethodInvokerRunner {

    /**
     * 返回方法包全部性能对比基准的类名列表，供上层 runner 聚合。
     *
     * @return 方法包分区基准与独立对比基准的类名
     */
    public static String[] benchmarkClasses() {
        return new String[]{
                MethodInvoker10Benchmark.class.getName(),
                MethodInvoker100Benchmark.class.getName(),
                MethodInvoker200Benchmark.class.getName(),
                MethodInvoker250Benchmark.class.getName(),
                MethodInvoker100ManyParameterBenchmark.class.getName(),
                MethodInvoker1000ManyParameterBenchmark.class.getName(),
                MethodInvoker1000SingleMethodBenchmark.class.getName()
        };
    }

    /**
     * 运行方法包全部性能对比基准。
     *
     * @param args JMH 运行参数（未使用，基准配置写在各类注解上）
     * @throws IOException JMH 启动失败时抛出
     */
    public static void main(String[] args) throws IOException {
        org.openjdk.jmh.Main.main(benchmarkClasses());

    }
}