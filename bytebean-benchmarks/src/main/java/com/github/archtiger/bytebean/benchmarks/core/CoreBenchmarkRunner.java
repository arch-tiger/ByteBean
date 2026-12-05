package com.github.archtiger.bytebean.benchmarks.core;

import com.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare.ConstructorInvokerRunner;
import com.github.archtiger.bytebean.benchmarks.core.invoker.field.compare.FieldInvokerBenchmarkRunner;
import com.github.archtiger.bytebean.benchmarks.core.invoker.method.compare.MethodInvokerRunner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * core 模块 JMH 基准总启动器。
 * <p>
 * 聚合 invoker 下三个领域 compare 子包的 runner（field / method / constructor）与拐点评分 runner，
 * 一次启动 core 模块全部基准。基准按「领域 → 功能」分包：性能对比在 compare 子包，
 * ByteBean 自身策略拐点在 degrade 子包，由 DegradeScoreBenchmarkRunner 单独管理，避免两类基准混在一起。
 *
 * @author ByteBean Dev
 */
public final class CoreBenchmarkRunner {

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
        classes.addAll(Arrays.asList(MethodInvokerRunner.benchmarkClasses()));
        classes.addAll(Arrays.asList(ConstructorInvokerRunner.benchmarkClasses()));
        classes.addAll(Arrays.asList(DegradeScoreBenchmarkRunner.benchmarkClasses()));
        return classes.toArray(new String[0]);
    }

    /**
     * 启动 core 模块全部 JMH 基准。
     *
     * @param args JMH 运行参数（未使用，基准配置写在各类注解上）
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(benchmarkClasses());
    }
}
