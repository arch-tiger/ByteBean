package com.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import java.io.IOException;

/**
 * FieldInvoker JMH 基准统一启动器。
 * <p>
 * 管理字段包全部性能对比基准：按 Bean 场景统一区间选取的 10 / 100 / 200 / 250，
 * 以及字段辅助基准 DocumentGetterBenchmark、FieldAccessorBenchmark。
 * 规模区间与构造器、方法域共用字段数 N（见 docs/测试规范.md 4.2.1）；
 * 阈值附近的密集扫描由 field.degrade 下的 FieldInvokerDegradeScoreBenchmark 单独覆盖，此处不重复。
 *
 * @author ZIJIDELU
 * @datetime 2026/1/21 14:21
 */
public class FieldInvokerBenchmarkRunner {

    /**
     * 返回字段包全部性能对比基准的类名列表，供上层 runner 聚合。
     *
     * @return 字段包分区基准与辅助基准的类名
     */
    public static String[] benchmarkClasses() {
        return new String[]{
                FieldInvoker10Benchmark.class.getName(),
                FieldInvoker100Benchmark.class.getName(),
                FieldInvoker200Benchmark.class.getName(),
                FieldInvoker250Benchmark.class.getName(),
                DocumentGetterBenchmark.class.getName(),
                FieldAccessorBenchmark.class.getName()
        };
    }

    /**
     * 运行字段包全部性能对比基准。
     *
     * @param args JMH 运行参数（未使用，基准配置写在各类注解上）
     * @throws IOException JMH 启动失败时抛出
     */
    public static void main(String[] args) throws IOException {
        org.openjdk.jmh.Main.main(benchmarkClasses());
    }
}
