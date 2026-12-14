package io.github.archtiger.bytebean.benchmarks;

import io.github.archtiger.bytebean.benchmarks.core.CoreBenchmarkRunner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 全模块 API 层性能对比基准启动器。
 * <p>
 * 聚合各模块的 compare runner（当前为 core）；机制层 raw 与降级校准 degrade 由各自入口独立运行。
 * 新增模块时只需在 {@link #benchmarkClasses()} 中登记该模块的 compare runner。
 *
 * @author ByteBean Dev
 */
public final class AllBenchmarksRunner {

    private AllBenchmarksRunner() {
    }

    /**
     * 返回全部模块的 JMH 基准类名列表。
     *
     * @return 所有模块 runner 管理的基准类名
     */
    public static String[] benchmarkClasses() {
        // 当前只有 core 模块；后续新增模块时在此追加其 runner 的 benchmarkClasses()
        final List<String> classes = new ArrayList<>();
        classes.addAll(Arrays.asList(CoreBenchmarkRunner.benchmarkClasses()));
        return classes.toArray(new String[0]);
    }

    /**
     * 启动全模块 JMH 基准。
     *
     * @param args JMH 运行参数（未使用，基准配置写在各类注解上）
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(benchmarkClasses());
    }
}
