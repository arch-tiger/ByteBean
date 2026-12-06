package com.github.archtiger.bytebean.benchmarks.core;

import com.github.archtiger.bytebean.benchmarks.core.invoker.constructor.degrade.ConstructorInvokerDegradeScoreBenchmark;
import com.github.archtiger.bytebean.benchmarks.core.invoker.field.degrade.FieldInvokerDegradeScoreBenchmark;
import com.github.archtiger.bytebean.benchmarks.core.invoker.method.degrade.MethodInvokerDegradeScoreBenchmark;

/**
 * 降级评分校准基准统一启动器。
 * <p>
 * 覆盖字段数量拐点（PF-006）、方法域（PF-004）与构造器域（PF-005）三组 JMH 基准，
 * 取代原先的单次快速验证脚本 {@code DegradeThresholdReport}。
 * 三个基准均位于各领域的 degrade 子包，与 compare 子包的性能对比基准分离，
 * 避免仅对比 ByteBean 两条内部路径的分值基准混入外部库横向对照。
 * <p>
 * 三组基准的规模点合计上百个，串行跑要几小时，工程迭代等不起，因此启动走
 * {@link BenchmarkShardParallelRunner} 的分片并行：规模点之间无先后依赖，各占一个核同时测，
 * 结束后合并成横向对比表，并按基准类各输出一张耗时曲线图到模块的 {@code target/degrade-score}。
 * 并发度、快速档与产物目录由系统属性控制，见该类的说明。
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
     * 按规模点分片并行启动字段、方法与构造器域的降级评分校准基准，字段域排在最前。
     *
     * @param args 未使用；基准配置写在各类注解上，并行度与档位由 {@code bench.parallel}、
     *             {@code bench.fast} 系统属性控制
     * @throws Exception 分片启动、日志读写或等待过程失败时抛出
     */
    public static void main(String[] args) throws Exception {
        BenchmarkShardParallelRunner.run(benchmarkClasses());
    }
}
