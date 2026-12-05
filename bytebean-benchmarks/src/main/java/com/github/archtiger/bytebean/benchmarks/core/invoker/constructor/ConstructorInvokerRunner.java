package com.github.archtiger.bytebean.benchmarks.core.invoker.constructor;

import java.io.IOException;

/**
 * ConstructorInvoker JMH 基准统一启动器。
 * <p>
 * 管理构造器包的性能对比基准（ConstructorInvoker100Benchmark）。
 * ConstructorInvokerDegradeScoreBenchmark 属于降级评分基准，由 core 包的
 * DegradeScoreBenchmarkRunner 统一管理，此处不重复登记。
 *
 * @author ByteBean Dev
 */
public final class ConstructorInvokerRunner {

    private ConstructorInvokerRunner() {
    }

    /**
     * 返回构造器包性能对比基准的类名列表，供上层 runner 聚合。
     *
     * @return 构造器包性能对比基准类名
     */
    public static String[] benchmarkClasses() {
        return new String[]{
                ConstructorInvoker100Benchmark.class.getName()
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
