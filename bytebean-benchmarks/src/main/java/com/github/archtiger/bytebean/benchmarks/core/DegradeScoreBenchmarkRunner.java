package com.github.archtiger.bytebean.benchmarks.core;

import com.github.archtiger.bytebean.benchmarks.core.invoker.constructor.degrade.ConstructorInvokerDegradeScoreBenchmark;
import com.github.archtiger.bytebean.benchmarks.core.invoker.field.degrade.FieldInvokerDegradeScoreBenchmark;
import com.github.archtiger.bytebean.benchmarks.core.invoker.method.degrade.MethodInvokerDegradeScoreBenchmark;

/**
 * 降级评分校准基准统一启动器。
 * <p>
 * 依次运行字段数量拐点（PF-006）、方法域（PF-004）与构造器域（PF-005）三组 JMH 基准，
 * 取代原先的单次快速验证脚本 {@code DegradeThresholdReport}。
 * 三个基准均位于各领域的 degrade 子包，与 compare 子包的性能对比基准分离，
 * 避免仅对比 ByteBean 两条内部路径的分值基准混入外部库横向对照。
 *
 * @author ByteBean Dev
 */
public final class DegradeScoreBenchmarkRunner {

    private DegradeScoreBenchmarkRunner() {
    }

    /**
     * 返回降级评分校准基准的类名列表，供上层 runner 聚合。
     *
     * @return 字段、方法、构造器域的降级评分基准类名
     */
    public static String[] benchmarkClasses() {
        return new String[]{
                FieldInvokerDegradeScoreBenchmark.class.getName(),
                MethodInvokerDegradeScoreBenchmark.class.getName(),
                ConstructorInvokerDegradeScoreBenchmark.class.getName()
        };
    }

    /**
     * 依次启动字段、方法与构造器域的降级评分校准基准，字段域排在最前。
     *
     * @param args JMH 运行参数（未使用，基准配置写在各类注解上）
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(benchmarkClasses());
    }
}
