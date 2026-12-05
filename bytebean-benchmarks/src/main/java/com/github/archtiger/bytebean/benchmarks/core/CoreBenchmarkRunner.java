package com.github.archtiger.bytebean.benchmarks.core;

import com.github.archtiger.bytebean.benchmarks.core.invoker.constructor.ConstructorInvokerRunner;
import com.github.archtiger.bytebean.benchmarks.core.invoker.field.FieldInvokerBenchmarkRunner;
import com.github.archtiger.bytebean.benchmarks.core.invoker.method.MethodInvokerRunner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * core 模块 JMH 基准总启动器。
 * <p>
 * 聚合 invoker 下三个包 runner（field / method / constructor）与降级评分 runner，
 * 一次启动 core 模块全部基准；评分基准由 DegradeScoreBenchmarkRunner 单独管理，避免重复登记。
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
        // 聚合各包 runner 与评分 runner，基准类名只在其所属包 runner 中维护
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
