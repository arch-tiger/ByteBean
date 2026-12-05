package com.github.archtiger.bytebean.benchmarks.core.invoker.field;

import java.io.IOException;

/**
 * FieldInvoker JMH 基准统一启动器。
 * <p>
 * 集中运行不同字段数量下的 FieldInvoker 性能基准类。
 *
 * @author ZIJIDELU
 * @datetime 2026/1/21 14:21
 */
public class FieldInvokerBenchmarkRunner {
    public static void main(String[] args) throws IOException {
        org.openjdk.jmh.Main.main(new String[]{
                FieldInvoker10Benchmark.class.getName(),
                FieldInvoker50Benchmark.class.getName(),
                FieldInvoker100Benchmark.class.getName(),
                FieldInvoker150Benchmark.class.getName(),
                FieldInvoker200Benchmark.class.getName(),
                FieldInvoker250Benchmark.class.getName(),
                FieldInvoker300Benchmark.class.getName(),
                FieldInvoker500Benchmark.class.getName(),
                FieldInvoker1000Benchmark.class.getName()
        });
    }
}
