package com.github.archtiger.bytebean.benchmarks.core;

import org.openjdk.jmh.annotations.Param;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * JMH 基准的「规模点分片 + 多进程并行」执行器。
 * <p>
 * 规模点（{@code @Param} 的每个取值）之间没有先后依赖，只需要最终横向对比，因此每个规模点
 * 都可以独占一个核并行测量。本执行器为每个 (基准类 × 规模点) 组合拉起一个独立的 JMH 子 JVM，
 * 按固定并发度调度，结束后从各分片日志解析结果行，合并成「规模点为行、基准方法为列」的横向对比表，
 * 并按基准类各输出一张耗时曲线 SVG 与一张 ECharts 交互 HTML。结论看曲线图与 {@code curve.csv}，
 * 分片日志与单分片 JSON 只是回查某个规模点时的原始记录。
 * <p>
 * 子 JVM 统一带 {@code -Djmh.ignoreLock=true}：JMH 默认抢占 {@code java.io.tmpdir/jmh.lock} 这个
 * 全局文件锁，只允许一个实例运行，不加该属性时并发分片会全部秒退。JMH 自身的临时产物都走
 * {@code File.createTempFile("jmh", ...)} 随机命名，互不覆盖，绕锁不会串数据。
 * <p>
 * 不用 {@code @Threads} 提速：JMH 的参数值是串行 trial，同一时刻只有一个规模点在跑，加线程不会
 * 缩短墙钟（iteration 是时间盒）；而同一规模点内的线程争抢幅度取决于该规模点自身的 cache 占用，
 * 会把两条路径的差值压扁、拐点位置扭曲。分片进程对所有规模点施加同等负载扰动，
 * 横向对比关系与拐点位置保持不变，只有绝对耗时整体偏高。
 * <p>
 * 可调参数（系统属性，IDEA 运行配置的 VM options 里给）：
 * <ul>
 *   <li>{@code bench.parallel}：并发子进程数，默认 {@code max(1, 可用核数 - 2)}；设 1 即串行。
 *       需要可对外引用的绝对数值时用 1 重跑。</li>
 *   <li>{@code bench.fast}：置 {@code 1} / {@code true} 时子进程追加 {@code -f 1 -wi 2 -w 1 -i 2 -r 1}，
 *       每 trial 约 4 秒，够看清曲线形状与拐点；写性能报告时不带该属性跑全量档。</li>
 *   <li>{@code bench.out}：分片日志、曲线图与结果文件的目录，默认取本模块构建产物所在的
 *       {@code bytebean-benchmarks/target/degrade-score}；该目录下每个跑得出数值点的基准类各一张
 *       {@code <基准类>.curve.svg} 与 {@code <基准类>.curve.html}，合并后的曲线数据写在
 *       {@code curve.csv}，一行一个 (基准方法 × 规模点)。</li>
 * </ul>
 * 子 JVM 的 classpath 取自本进程的 {@code java.class.path}。IDEA 若把「缩短命令行」设成使该属性
 * 不可用的形式，本执行器在启动分片前直接报错并提示改法。
 *
 * @author ByteBean Dev
 */
public final class BenchmarkShardParallelRunner {

    /** 并发子进程数的系统属性名。 */
    private static final String PARALLEL_PROPERTY = "bench.parallel";

    /** 快速档开关的系统属性名，取值 {@code 1} 或 {@code true} 生效。 */
    private static final String FAST_PROPERTY = "bench.fast";

    /** 分片产物目录的系统属性名。 */
    private static final String OUT_DIR_PROPERTY = "bench.out";

    /** 合并后导出的曲线数据文件名，放在产物目录下，一行一个 (基准方法 × 规模点)，供外部工具二次绘图。 */
    private static final String CSV_FILE_NAME = "curve.csv";

    /** 曲线图文件名后缀，每个基准类一份 SVG，浏览器与 IDEA 内置预览都能直接打开。 */
    private static final String CHART_SUFFIX = ".curve.svg";

    /** 失败归并摘要里最多列举的分片标签数，超过则省略，避免上百条同因失败淹没结论。 */
    private static final int FAILURE_LABEL_LIMIT = 10;

    /** 曲线图配色，SVG 与 HTML 交互图共用，按方法顺序循环取用。 */
    static final List<String> CHART_COLORS =
            List.of("#1f77b4", "#d62728", "#2ca02c", "#9467bd", "#ff7f0e", "#17becf");

    /** 曲线图整体宽度（像素）。 */
    private static final int CHART_WIDTH = 900;

    /** 数值表行高（像素）。 */
    private static final int TABLE_ROW_HEIGHT = 15;

    /** 曲线图绘图区边界（像素）：左右留刻度与标签，上下留标题、图例与规模点标签。 */
    private static final int CHART_LEFT = 78;
    private static final int CHART_RIGHT = 878;
    private static final int CHART_TOP = 108;
    private static final int CHART_BOTTOM = 320;

    /** 失败摘要中保留的子进程报错最大长度，超出截断，完整内容看分片日志。 */
    private static final int ERROR_SUMMARY_LIMIT = 160;

    /** 快速档追加的 JMH 参数：1 次 fork、2 轮 1 秒预热、2 轮 1 秒测量。 */
    private static final List<String> FAST_ARGS = List.of("-f", "1", "-wi", "2", "-w", "1", "-i", "2", "-r", "1");

    /**
     * JMH 结果表 Mode 列的取值集合（见 {@code Mode.shortLabel}）。
     * <p>
     * 用于在日志中认出结果行：预热与测量的逐轮输出（{@code # Warmup Iteration 1: ...}）不含这些标记。
     */
    private static final Set<String> MODE_TOKENS = Set.of("avgt", "thrpt", "samp", "ss");

    /** 样本数只有一轮时 JMH 把 Cnt 列输出为空白，按整数识别时跳过。 */
    private static final Pattern INTEGER_TOKEN = Pattern.compile("-?\\d+");

    /** 报错行开头的异常类名（可带包名），摘要中剥掉后只剩可读原因。 */
    private static final Pattern EXCEPTION_PREFIX =
            Pattern.compile("^(?:[A-Za-z_$][A-Za-z0-9_$]*\\.)+[A-Za-z_$][A-Za-z0-9_$]*(?:Exception|Error):\\s*");

    /** 耗时低于显示精度时 JMH 用「≈ 10ⁿ」代替数值，该标记独立成列。 */
    private static final String APPROXIMATE_TOKEN = "≈";

    /** 误差列与 Score 列之间的分隔标记。 */
    private static final String ERROR_TOKEN = "±";

    /** 字节码路径基准方法名的固定前缀。 */
    private static final String BYTECODE_PREFIX = "byteCode";

    /**
     * 回退路径基准方法名的前缀集合。
     * <p>
     * 三个降级基准分别用 {@code varHandle} 与 {@code methodHandle} 命名回退路径，
     * 加速比列按「去掉路径前缀后的同名后缀」把两条路径配成一对。
     */
    private static final List<String> FALLBACK_PREFIXES = List.of("varHandle", "methodHandle", "handle");

    /** 字节码路径被 generator 降级、只测到 null 判断时加速比列的标记。 */
    private static final String DEGRADED = "降级";

    /** 规模点里的数字序列，用于排序与调度权重估算。 */
    private static final Pattern SCALE_NUMBER = Pattern.compile("\\d+");

    /** 数值或规模缺失时的表格占位符。 */
    private static final String NOT_AVAILABLE = "-";

    /** JSON 结果文件里的数值写法（JMH 可能输出整数、小数或科学计数法）。 */
    private static final String JSON_NUMBER = "-?\\d+(?:\\.\\d+)?(?:[eE][-+]?\\d+)?";

    /** 每个结果对象的起始标记：benchmark 名之后紧跟该对象的 primaryMetric 与 params。 */
    private static final Pattern JSON_BENCHMARK =
            Pattern.compile("\"benchmark\"\\s*:\\s*\"([^\"]+)\"");

    /** primaryMetric 里的得分。 */
    private static final Pattern JSON_SCORE = Pattern.compile("\"score\"\\s*:\\s*(" + JSON_NUMBER + ")");

    /** primaryMetric 里的误差，JMH 未给出时该字段为 null，正则自然不命中。 */
    private static final Pattern JSON_SCORE_ERROR =
            Pattern.compile("\"scoreError\"\\s*:\\s*(" + JSON_NUMBER + ")");

    /** primaryMetric 里的单位。 */
    private static final Pattern JSON_SCORE_UNIT = Pattern.compile("\"scoreUnit\"\\s*:\\s*\"([^\"]*)\"");

    /** params 对象，本模块基准只有一个 @Param 字段。 */
    private static final Pattern JSON_PARAMS = Pattern.compile("\"params\"\\s*:\\s*\\{([^}]*)}");

    /** params 对象里的单个键值对。 */
    private static final Pattern JSON_PARAM_ENTRY =
            Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"");

    private BenchmarkShardParallelRunner() {
    }

    /**
     * 把给定基准类按规模点切片，以多进程并行跑完并输出横向对比表。
     *
     * @param benchmarkClasses 基准类全限定名列表，每个类至多一个 {@code @Param} 字段
     * @throws IOException         子进程启动、日志读写失败，或 classpath / JDK 路径不可用
     * @throws InterruptedException 等待分片结束过程中当前线程被中断（IDEA 停止按钮即此路径）
     */
    public static void run(String[] benchmarkClasses) throws IOException, InterruptedException {
        final List<Shard> shards = plan(benchmarkClasses);
        final int parallel = resolveParallel(shards.size());
        final boolean fast = isFastTier();
        final Path outDir = resolveOutputDir();
        final String classpath = resolveClasspath();
        final String javaExecutable = resolveJavaExecutable();
        final String cpu = describeCpu(parallel, fast);
        Files.createDirectories(outDir);

        System.out.println("跑分环境：" + cpu);
        System.out.printf("分片并行：%d 个规模点作业，并发度 %d，%s，产物目录 %s%n",
                shards.size(), parallel, fast ? "快速档" : "全量档", outDir);
        System.out.println("提示：并行期间各规模点互相争抢 CPU，Score 绝对值高于串行跑法，只用于规模点之间的横向对比与拐点定位。");
        System.out.println("提示：目录下的 .log / -jmh.json 是分片原始记录，只在某个规模点缺数据时回查，正常收尾只看曲线图。");
        System.out.flush();

        final ExecutorService pool = Executors.newFixedThreadPool(parallel);
        final List<Process> liveProcesses = Collections.synchronizedList(new ArrayList<>());
        // IDEA 停止按钮 / Ctrl-C 让父进程退出时，兜底杀掉仍在跑的子 JVM，避免残留进程继续占满 CPU
        Runtime.getRuntime().addShutdownHook(new Thread(() -> liveProcesses.forEach(Process::destroyForcibly)));
        final List<ShardResult> results = new ArrayList<>();
        try {
            final List<Future<ShardResult>> futures = new ArrayList<>(shards.size());
            for (Shard shard : shards) {
                futures.add(pool.submit(() -> execute(shard, outDir, classpath, javaExecutable, fast, liveProcesses)));
            }
            final long startNanos = System.nanoTime();
            for (int index = 0; index < futures.size(); index++) {
                final Shard shard = shards.get(index);
                try {
                    results.add(await(futures.get(index), index + 1, futures.size()));
                } catch (IOException e) {
                    // 单个分片启动失败不该让其余上百个分片的结果作废，记为异常后继续收集
                    System.out.printf("[%d/%d] %s 失败：%s%n", index + 1, futures.size(), shard.label(), e.getMessage());
                    System.out.flush();
                    results.add(new ShardResult(shard, List.of(), 0L, e.getMessage()));
                }
            }
            System.out.printf("%n全部分片结束，总墙钟 %.1f 分钟。%n",
                    (System.nanoTime() - startNanos) / 60_000_000_000.0);
        } finally {
            pool.shutdownNow();
        }
        report(results, fast, cpu, outDir);
    }

    /**
     * 等待单个分片结束并打印进度。
     *
     * @param future 分片任务
     * @param done   已完成分片序号，从 1 开始
     * @param total  分片总数
     * @return 分片结果
     * @throws IOException         分片内部的 IO 失败
     * @throws InterruptedException 等待被中断
     */
    private static ShardResult await(Future<ShardResult> future, int done, int total)
            throws IOException, InterruptedException {
        final ShardResult result;
        try {
            result = future.get();
        } catch (ExecutionException e) {
            throw new IOException("分片任务执行失败: " + e.getCause(), e.getCause());
        }
        System.out.printf("[%d/%d] %s 用时 %.0fs，结果行 %d%s%n", done, total, result.shard().label(),
                result.millis() / 1000.0, result.rows().size(),
                result.failure() == null ? "" : "，异常：" + result.failure());
        System.out.flush();
        return result;
    }

    /**
     * 枚举分片作业：每个基准类的 {@code @Param} 取值各成一个作业。
     * <p>
     * 规模点列表直接读注解，不在本类重复维护，避免与基准类里的采样点漂移。
     *
     * @param benchmarkClasses 基准类全限定名列表
     * @return 按调度顺序排列的作业列表
     * @throws IOException 基准类加载失败，或存在多个 {@code @Param} 字段
     */
    private static List<Shard> plan(String[] benchmarkClasses) throws IOException {
        final List<Shard> shards = new ArrayList<>();
        for (String className : benchmarkClasses) {
            final Class<?> benchmarkClass;
            try {
                // initialize=false：只读注解，不触发基准类的静态初始化
                benchmarkClass = Class.forName(className, false, BenchmarkShardParallelRunner.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new IOException("基准类不存在（确认 JMH 注解处理器已产出 class）: " + className, e);
            }
            final Field paramField = findParamField(benchmarkClass);
            if (paramField == null) {
                shards.add(new Shard(className, null, null, 0));
                continue;
            }
            for (String value : paramField.getAnnotation(Param.class).value()) {
                shards.add(new Shard(className, paramField.getName(), value, primarySize(value)));
            }
        }
        // LPT 调度：规模大的作业（动态类生成与装载更重）先派出，避免尾部只剩长作业拖慢整体
        shards.sort(Comparator.comparingInt(Shard::primarySize).reversed());
        return shards;
    }

    /**
     * 取基准类的规模维度字段。
     *
     * @param benchmarkClass 基准类
     * @return 带 {@code @Param} 的字段，无参数基准返回 null
     * @throws IOException 存在多个 {@code @Param} 字段，无法按单一维度切片
     */
    private static Field findParamField(Class<?> benchmarkClass) throws IOException {
        final List<Field> fields = Arrays.stream(benchmarkClass.getDeclaredFields())
                .filter(field -> field.isAnnotationPresent(Param.class))
                .toList();
        if (fields.size() > 1) {
            throw new IOException("基准类 " + benchmarkClass.getName() + " 有 " + fields.size()
                    + " 个 @Param 字段，分片执行只支持单一规模维度，请改用串行跑法");
        }
        return fields.isEmpty() ? null : fields.get(0);
    }

    /**
     * 启动一个分片子 JVM，等它跑完并解析结果：优先取控制台日志，日志不可用或没有结果行时回读 JMH 的 JSON 结果文件。
     *
     * @param shard         待跑作业
     * @param outDir        产物目录
     * @param classpath     传给子进程的 classpath
     * @param javaExecutable 子进程 java 可执行文件路径
     * @param fast          是否使用快速档
     * @param liveProcesses 运行中进程登记表，供父进程退出时兜底销毁
     * @return 分片结果，含解析出的结果行与异常说明
     * @throws IOException         进程启动失败
     * @throws InterruptedException 等待子进程结束被中断
     */
    private static ShardResult execute(Shard shard, Path outDir, String classpath, String javaExecutable,
                                       boolean fast, List<Process> liveProcesses)
            throws IOException, InterruptedException {
        final Path logFile = outDir.resolve(shard.fileStem() + ".log");
        final Path resultFile = outDir.resolve(shard.fileStem() + "-jmh.json");
        final long startedAt = System.nanoTime();
        final Process process = new ProcessBuilder(buildCommand(shard, classpath, javaExecutable, resultFile, fast))
                .redirectErrorStream(true)
                .redirectOutput(logFile.toFile())
                .start();
        liveProcesses.add(process);
        try {
            final int exitCode = process.waitFor();
            final long millis = (long) ((System.nanoTime() - startedAt) / 1_000_000.0);
            // 「日志读不出来」与「日志里没有结果行」是两类问题：前者多为编码或权限，后者才是基准输出异常，摘要必须能区分
            List<String> lines = List.of();
            String readFailure = null;
            try {
                lines = readLines(logFile);
            } catch (IOException e) {
                readFailure = "日志读取失败：" + e.getMessage();
            }
            List<Row> rows = parseRows(lines, shard);
            if (rows.isEmpty()) {
                // 控制台日志只是展示层，JMH 写的 JSON 才是完整结果：日志缺失或读不出时回读 JSON，避免整批规模点因日志问题作废
                rows = parseJsonRows(resultFile, shard);
            }
            if (rows.isEmpty()) {
                // 没有结果行时把日志里的首条报错直接带进摘要，日志本身只是排查材料，不再逐条贴路径
                final String error = readFailure != null ? readFailure : firstErrorLine(lines);
                return new ShardResult(shard, List.of(), millis,
                        "退出码 " + exitCode + (error == null ? "，日志未解析到结果行" : "，" + error));
            }
            if (exitCode != 0) {
                return new ShardResult(shard, rows, millis,
                        "退出码 " + exitCode + "，结果已解析但需核对该分片日志");
            }
            return new ShardResult(shard, rows, millis, null);
        } catch (InterruptedException e) {
            // 父线程被中断（停止任务）时立刻收掉子 JVM，否则它会继续占着一个核跑完全部 trial
            process.destroyForcibly();
            throw e;
        } finally {
            liveProcesses.remove(process);
        }
    }

    /**
     * 拼装分片子进程的 JMH 命令行。
     *
     * @param shard          待跑作业
     * @param classpath      子进程 classpath
     * @param javaExecutable 子进程 java 可执行文件路径
     * @param resultFile     该分片的 JMH 结果文件（JSON）
     * @param fast           是否使用快速档
     * @return 可直接交给 {@link ProcessBuilder} 的参数列表
     */
    private static List<String> buildCommand(Shard shard, String classpath, String javaExecutable,
                                             Path resultFile, boolean fast) {
        final List<String> command = new ArrayList<>();
        command.add(javaExecutable);
        // JMH 的 Runner 默认抢占 java.io.tmpdir/jmh.lock 这个全局文件锁，只允许一个实例运行，
        // 并发分片会因此全部秒退。JMH 的其余临时产物都走 File.createTempFile("jmh", ...) 随机命名，
        // 互不覆盖，所以绕开该锁是安全的；属性由 Boolean.getBoolean 在 Runner 类初始化时读取，必须放在 JVM 参数区。
        command.add("-Djmh.ignoreLock=true");
        // 中文 Windows 的默认字符集是 GBK，结果行里的 ± 会落盘成非法 UTF-8 字节，父进程按 UTF-8 读日志会整体读失败；
        // 固定子进程字符集为 UTF-8，日志在任何平台都以同一编码落盘。属性须放在 JVM 参数区。
        command.add("-Dfile.encoding=UTF-8");
        command.add("-cp");
        command.add(classpath);
        command.add("org.openjdk.jmh.Main");
        if (shard.paramName() != null) {
            // 只跑该分片负责的规模点，其余取值由兄弟进程并行覆盖
            command.add("-p");
            command.add(shard.paramName() + "=" + shard.paramValue());
        }
        if (fast) {
            command.addAll(FAST_ARGS);
        }
        command.add("-rf");
        command.add("json");
        command.add("-rff");
        command.add(resultFile.toString());
        // JMH 的位置参数是基准名正则，类全限定名即可选中该类下的全部基准方法
        command.add(shard.className());
        return command;
    }

    /**
     * 逐行读取子进程日志。
     * <p>
     * 固定按 UTF-8 解码（{@code Files.readAllLines} 的默认行为），与 {@code buildCommand} 给子进程指定的
     * {@code -Dfile.encoding=UTF-8} 配对；解码失败必须抛出而不是当成空日志，否则编码问题会被误报成
     * 「日志未解析到结果行」。
     *
     * @param logFile 日志路径
     * @return 日志行列表，文件为空时返回空列表
     * @throws IOException 日志不存在或内容不是合法 UTF-8
     */
    private static List<String> readLines(Path logFile) throws IOException {
        return Files.readAllLines(logFile);
    }

    /**
     * 从子进程日志里挑出第一条报错说明，用作分片失败摘要。
     * <p>
     * JMH 的启动期失败以 {@code ERROR:} 开头（基准未注册、抢锁失败等都在这里），运行期异常通常落在
     * {@code Exception in thread ...} 或异常类名行；堆栈帧行只含类名不含原因，跳过不取。
     *
     * @param lines 子进程日志行
     * @return 单行报错摘要，未发现报错行时返回 {@code null}
     */
    private static String firstErrorLine(List<String> lines) {
        for (String line : lines) {
            final String trimmed = line.trim();
            if (trimmed.startsWith("at ") || trimmed.startsWith("Caused by:")) {
                continue;
            }
            final int marker = trimmed.indexOf("ERROR:");
            if (marker >= 0) {
                return summarizeError(trimmed.substring(marker + "ERROR:".length()));
            }
            if (trimmed.contains("Exception") || trimmed.contains("Error:")) {
                return summarizeError(trimmed);
            }
        }
        return null;
    }

    /**
     * 整理报错原文：剥掉异常类名前缀，只留可读原因并按长度截断。
     *
     * @param raw 命中的报错文本
     * @return 可直接打印的单行摘要
     */
    private static String summarizeError(String raw) {
        final String body = EXCEPTION_PREFIX.matcher(raw.trim()).replaceFirst("");
        return body.length() <= ERROR_SUMMARY_LIMIT ? body : body.substring(0, ERROR_SUMMARY_LIMIT) + "…";
    }

    /**
     * 从 JMH 输出里抽取结果表的基准行。
     * <p>
     * 结果行的列序为「基准名 [参数列] Mode [Cnt] Score [± Error] Units」，其中 Cnt 在只有一轮样本时
     * 输出为空白、耗时低于显示精度时 Score 变成「≈ 10ⁿ」两列，因此按标记前推而不是按固定下标取列。
     * 推不出完整列序的行保留原文，交给人工核对而不是丢弃。
     *
     * @param lines 子进程日志行
     * @param shard 日志所属作业，提供基准类简名
     * @return 解析出的结果行列表
     */
    private static List<Row> parseRows(List<String> lines, Shard shard) {
        final List<Row> rows = new ArrayList<>();
        for (String line : lines) {
            final String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                // JMH 的进度、参数矩阵与统计说明行都以 # 开头
                continue;
            }
            final List<String> tokens = Arrays.asList(trimmed.split("\\s+"));
            final int modeIndex = indexOfMode(tokens);
            // 表头行的 Mode 标记前是 Benchmark，不是数据
            if (modeIndex < 1 || "Benchmark".equals(tokens.get(0))) {
                continue;
            }
            // Mode 之前是基准名与规模列；本模块基准只有一个参数列
            final String scale = modeIndex >= 2 ? tokens.get(1) : NOT_AVAILABLE;
            int index = modeIndex + 1;
            if (index < tokens.size() && INTEGER_TOKEN.matcher(tokens.get(index)).matches()) {
                index++;
            }
            if (index >= tokens.size()) {
                rows.add(new Row(shard.simpleClassName(), lastSegment(tokens.get(0)), scale,
                        NOT_AVAILABLE, null, NOT_AVAILABLE, trimmed));
                continue;
            }
            String score;
            if (APPROXIMATE_TOKEN.equals(tokens.get(index))) {
                score = APPROXIMATE_TOKEN + " " + tokens.get(Math.min(index + 1, tokens.size() - 1));
                index += 2;
            } else {
                score = tokens.get(index);
                index++;
            }
            String error = null;
            if (index < tokens.size() && ERROR_TOKEN.equals(tokens.get(index))) {
                error = tokens.get(Math.min(index + 1, tokens.size() - 1));
                index += 2;
            }
            final String units = index < tokens.size() ? tokens.get(index) : NOT_AVAILABLE;
            // 仍有富余 token 说明列序与预期不符，留原文供人工核对
            final boolean leftover = index < tokens.size() - 1;
            rows.add(new Row(shard.simpleClassName(), lastSegment(tokens.get(0)), scale, score, error, units,
                    leftover ? trimmed : null));
        }
        return rows;
    }

    /**
     * 从分片的 JMH JSON 结果文件里抽取结果行，作为日志解析失败时的兜底。
     * <p>
     * JMH 的 JSON 是「一个结果对象一个 benchmark 名」的扁平结构，对象内的 {@code primaryMetric} 与
     * {@code params} 都排在其后，因此按 benchmark 名切段、段内取指标即可，无需引入 JSON 解析库。
     * 取不到得分的对象（JMH 对该结果给出 null）直接跳过，不产出无法绘图的行。
     *
     * @param resultFile 该分片的 JMH 结果文件（JSON）
     * @param shard      日志所属作业，提供基准类简名与规模点兜底
     * @return 解析出的结果行列表；文件缺失、不可读或没有可用得分时返回空列表
     */
    private static List<Row> parseJsonRows(Path resultFile, Shard shard) {
        final String text;
        try {
            text = Files.readString(resultFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return List.of();
        }
        // 先定位所有 benchmark 名，相邻两个名字之间的文本即一个结果对象的正文
        final List<Integer> starts = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        final Matcher headers = JSON_BENCHMARK.matcher(text);
        while (headers.find()) {
            starts.add(headers.end());
            names.add(headers.group(1));
        }
        final List<Row> rows = new ArrayList<>();
        for (int index = 0; index < names.size(); index++) {
            final int begin = starts.get(index);
            final int end = index + 1 < starts.size() ? starts.get(index + 1) : text.length();
            final String body = text.substring(begin, end);
            final Matcher score = JSON_SCORE.matcher(body);
            if (!score.find()) {
                continue;
            }
            final Matcher error = JSON_SCORE_ERROR.matcher(body);
            final Matcher unit = JSON_SCORE_UNIT.matcher(body);
            rows.add(new Row(shard.simpleClassName(), lastSegment(names.get(index)), jsonScale(body, shard),
                    score.group(1), error.find() ? error.group(1) : null,
                    unit.find() ? unit.group(1) : NOT_AVAILABLE, null));
        }
        return rows;
    }

    /**
     * 取 JSON 结果对象里的规模点取值。
     *
     * @param body  结果对象正文
     * @param shard 所属作业，无参基准直接用它记的规模点
     * @return 规模点取值，params 为空时返回 {@code -}
     */
    private static String jsonScale(String body, Shard shard) {
        if (shard.paramName() == null) {
            return NOT_AVAILABLE;
        }
        final Matcher params = JSON_PARAMS.matcher(body);
        if (!params.find()) {
            return NOT_AVAILABLE;
        }
        final Matcher entry = JSON_PARAM_ENTRY.matcher(params.group(1));
        // 本模块基准只有一个 @Param 字段，取第一个键值对的值即可
        return entry.find() ? entry.group(2) : NOT_AVAILABLE;
    }

    /**
     * 定位结果行中的 Mode 列。
     *
     * @param tokens 切分后的日志行
     * @return Mode 列下标，未命中返回 -1
     */
    private static int indexOfMode(List<String> tokens) {
        for (int index = 1; index < tokens.size(); index++) {
            if (MODE_TOKENS.contains(tokens.get(index))) {
                return index;
            }
        }
        return -1;
    }

    /**
     * 取点号分隔路径的最后一段。
     *
     * @param name 基准名，JMH 输出里包名可能被缩写
     * @return 最后一段
     */
    private static String lastSegment(String name) {
        final int split = name.lastIndexOf('.');
        return split < 0 ? name : name.substring(split + 1);
    }

    /**
     * 输出按基准类分组的横向对比表，并把曲线画成 SVG、把曲线数据导出成 CSV。
     * <p>
     * 表格与图表是这次跑分的结论，分片日志只是原始记录：失败摘要按原因归并，不再逐条重复日志路径。
     *
     * @param results 全部分片结果
     * @param fast    是否快速档，影响表格附注措辞
     * @param cpu     跑分环境说明（CPU 型号、核数、并发度、档位），标注在曲线图底部
     * @param outDir  产物目录，曲线图与 CSV 写到这里
     * @throws IOException 图表或 CSV 写入失败
     */
    private static void report(List<ShardResult> results, boolean fast, String cpu, Path outDir) throws IOException {
        final Map<String, Map<String, Map<String, Row>>> grouped = new TreeMap<>();
        final Map<String, List<String>> failures = new LinkedHashMap<>();
        final List<String> unparsed = new ArrayList<>();
        for (ShardResult result : results) {
            if (result.failure() != null) {
                failures.computeIfAbsent(result.failure(), key -> new ArrayList<>()).add(result.shard().label());
            }
            for (Row row : result.rows()) {
                grouped.computeIfAbsent(row.benchmarkClass(), key -> new TreeMap<>())
                        .computeIfAbsent(row.methodName(), key -> new TreeMap<>(BenchmarkShardParallelRunner::compareScale))
                        .put(row.scale(), row);
                if (row.raw() != null) {
                    unparsed.add(row.raw());
                }
            }
        }

        for (Map.Entry<String, Map<String, Map<String, Row>>> entry : grouped.entrySet()) {
            printClassTable(entry.getKey(), entry.getValue());
        }
        final List<Path> charts = new ArrayList<>();
        // 分值口径按基准类解析一次，图表横轴与表格分值列共用
        final Map<String, String> fqnBySimple = new HashMap<>();
        results.forEach(result -> fqnBySimple.put(result.shard().simpleClassName(), result.shard().className()));
        for (Map.Entry<String, Map<String, Map<String, Row>>> entry : grouped.entrySet()) {
            final Map<String, Double> scaleScores = resolveScaleScores(fqnBySimple.get(entry.getKey()), entry.getValue());
            final Path chart = writeClassChart(entry.getKey(), entry.getValue(), scaleScores, cpu, outDir);
            if (chart != null) {
                charts.add(chart);
            }
        }
        final Path csv = outDir.resolve(CSV_FILE_NAME);
        Files.write(csv, csvLines(grouped), StandardCharsets.UTF_8);
        // 曲线数据落盘后同步渲染交互图，省去为看拐点再单独跑一次出图命令
        final List<Path> htmlCharts = DegradeCurveHtmlGenerator.generate(csv);

        if (!failures.isEmpty()) {
            System.out.println();
            System.out.println("以下分片未正常结束，对应规模点在曲线图上断线：");
            // 上百个分片容易因同一个前置条件集体失败（classpath 不可用、基准未注册等），按原因归并才看得出是批量问题而不是零散缺数据
            failures.forEach((reason, labels) -> System.out.println("  " + reason + "（" + labels.size() + " 个分片）："
                    + String.join(", ", labels.subList(0, Math.min(labels.size(), FAILURE_LABEL_LIMIT)))
                    + (labels.size() > FAILURE_LABEL_LIMIT ? " …" : "")));
        }
        if (!unparsed.isEmpty()) {
            System.out.println();
            System.out.println("以下结果行列序不符合预期，需人工核对：");
            unparsed.forEach(line -> System.out.println("  " + line));
        }
        System.out.println();
        System.out.println("曲线图：");
        if (charts.isEmpty()) {
            System.out.println("  无有效数值点，未生成");
        } else {
            charts.forEach(chart -> System.out.println("  " + chart));
        }
        System.out.println("交互曲线图：");
        if (htmlCharts.isEmpty()) {
            System.out.println("  无有效数值点，未生成");
        } else {
            htmlCharts.forEach(chart -> System.out.println("  " + chart));
        }
        System.out.println("曲线数据：" + csv);
        System.out.println("分片日志：" + outDir + " 下的 *.log 与 *-jmh.json，仅在回查单个规模点时打开");
        System.out.println("说明：字节码路径由 generator 动态生成，规模点超过其体积预算阈值时 of() 按设计返回 null（即降级），"
                + "此时基准只测到一次 null 判断，耗时接近 0。");
        System.out.println("说明：所以曲线上的极低点或断线表示该规模点字节码路径不可测，并非更快；阈值左侧才是两条路径可比的区间。");
        System.out.println("说明：加速比 = 回退路径耗时 / 字节码路径耗时，倍数掉向 1 或标「降级」的那一档就是拐点起点。");
        if (fast) {
            System.out.println("说明：本次为快速档，样本量小、误差偏大，只用于观察曲线形状与拐点位置；"
                    + "出报告请去掉 -Dbench.fast 跑全量档。");
        }
    }

    /**
     * 取基准类的规模点分值口径：约定基准类提供 {@code public static double budgetScore(String scale)}。
     * <p>
     * 没有该方法（如字段域按字段数量阈值降级，没有分值概念）或某个规模点算不出分值时返回空表，
     * 图表退回规模点横轴。
     *
     * @param className 基准类全限定名
     * @param byMethod  方法名 → （规模点 → 结果行）
     * @return 规模点 → 分值；口径不可用时为空表
     */
    private static Map<String, Double> resolveScaleScores(String className,
                                                          Map<String, Map<String, Row>> byMethod) {
        final Map<String, Double> scores = new TreeMap<>();
        if (className == null) {
            return scores;
        }
        final Method budgetScore;
        try {
            // initialize=false：只取方法签名，不触发基准类静态初始化
            final Class<?> benchmarkClass =
                    Class.forName(className, false, BenchmarkShardParallelRunner.class.getClassLoader());
            budgetScore = benchmarkClass.getMethod("budgetScore", String.class);
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
            // 基准类签名里引用了缺失的类型时同样退回规模点横轴，不让画图问题毁掉整次跑分
            return scores;
        }
        for (Map<String, Row> rowsByScale : byMethod.values()) {
            for (String scale : rowsByScale.keySet()) {
                try {
                    scores.put(scale, ((Double) budgetScore.invoke(null, scale)).doubleValue());
                } catch (IllegalAccessException | InvocationTargetException e) {
                    // 任一规模点算不出分值就整体退回规模点横轴，避免横轴残缺
                    return new TreeMap<>();
                }
            }
        }
        return scores;
    }

    /**
     * 生成曲线数据的 CSV 行：一行一个 (基准方法 × 规模点)。
     * <p>
     * 分组结构本身已按「类名 → 方法名 → 规模点升序」排序，导出即为可直接绘图的顺序。
     * 降级点的 Score 是 JMH 的近似写法（如 {@code ≈ 10⁻²}），原样保留，绘图时按缺失值处理。
     *
     * @param grouped 基准类简名 → （方法名 → （规模点 → 结果行））
     * @return 含表头的 CSV 行列表
     */
    private static List<String> csvLines(Map<String, Map<String, Map<String, Row>>> grouped) {
        final List<String> lines = new ArrayList<>();
        lines.add("benchmark,method,scale,score,error,units");
        grouped.forEach((benchmark, byMethod) -> byMethod.forEach((method, byScale) ->
                byScale.forEach((scale, row) -> lines.add(String.join(",", benchmark, method, scale,
                        row.scoreText(), row.errorText() == null ? "" : row.errorText(), row.units())))));
        return lines;
    }

    /**
     * 把单个基准类各方法的单次调用耗时画成一张 SVG 折线图，写进产物目录。
     * <p>
     * 纵轴取对数刻度：字节码路径在 generator 降级前后与回退路径能差几个数量级，线性轴会把较小的那条压成
     * 贴底直线，拐点看不出来。横轴优先取体积预算分值并升序排布，拐点直接落在分值轴上；基准没有分值口径
     * （如字段域按字段数量阈值降级）时退回规模点等距排布，密集采样段得以展开，而不是被数值间距挤成一团。
     * Score 解析不出数值的点（降级后的 {@code ≈ 10ⁿ}、缺测）断开折线，避免连出「不可测等于更快」的假趋势。
     * 折线下方按规模点逐行列出分值与各方法耗时，图上只保留刻度，具体数值查表。
     *
     * @param className    基准类简名，用作文件名与标题
     * @param byMethod     方法名 → （规模点 → 结果行）
     * @param scaleScores  规模点 → 体积预算分值，为空表示该基准没有分值口径
     * @param cpu          跑分环境说明，标注在图形底部，供跨次跑分对比时核对
     * @param outDir       产物目录
     * @return 图表路径；该类没有任何可绘制数值点时返回 {@code null}，不出图
     * @throws IOException 图表写入失败
     */
    private static Path writeClassChart(String className, Map<String, Map<String, Row>> byMethod,
                                        Map<String, Double> scaleScores, String cpu,
                                        Path outDir) throws IOException {
        final List<String> methods = new ArrayList<>(byMethod.keySet());
        final Set<String> scaleSet = new TreeSet<>(BenchmarkShardParallelRunner::compareScale);
        byMethod.values().forEach(rowsByScale -> scaleSet.addAll(rowsByScale.keySet()));
        // 分值齐全才换横轴，缺一个规模点就退回等距，避免横轴出现无定义的空档
        final boolean numericX = !scaleScores.isEmpty() && scaleSet.stream().allMatch(scaleScores::containsKey);
        final List<String> scales = numericX
                ? scaleSet.stream().sorted(Comparator.comparingDouble((String scale) -> scaleScores.get(scale))
                        .thenComparing(BenchmarkShardParallelRunner::compareScale)).toList()
                : new ArrayList<>(scaleSet);
        final double xMin = numericX ? scaleScores.get(scales.get(0)) : 0D;
        final double xMax = numericX ? scaleScores.get(scales.get(scales.size() - 1)) : 0D;

        // 每个方法一列 log10(Score)，与 scales 对齐；NaN 表示该规模点画不出点
        final List<double[]> logScores = new ArrayList<>();
        double minLog = Double.POSITIVE_INFINITY;
        double maxLog = Double.NEGATIVE_INFINITY;
        for (String method : methods) {
            final Map<String, Row> rowsByScale = byMethod.get(method);
            final double[] column = new double[scales.size()];
            for (int index = 0; index < scales.size(); index++) {
                final Row row = rowsByScale.get(scales.get(index));
                final double score = row == null ? Double.NaN : parseScore(row.scoreText());
                column[index] = Double.isNaN(score) || score <= 0D ? Double.NaN : Math.log10(score);
                if (!Double.isNaN(column[index])) {
                    minLog = Math.min(minLog, column[index]);
                    maxLog = Math.max(maxLog, column[index]);
                }
            }
            logScores.add(column);
        }
        if (Double.isInfinite(maxLog)) {
            return null;
        }

        // 上下留白按整段跨度的比例，保证最值点不贴边、断线处也看得出是断而不是零
        final double span = Math.max(maxLog - minLog, 0.2D);
        final double lo = minLog - span * 0.12D;
        final double hi = maxLog + span * 0.12D;

        final StringBuilder svg = new StringBuilder();
        // 数值表排在横轴标签下方，行数等于规模点数，图高随之计算而不是写死
        final int tableTop = CHART_BOTTOM + 56;
        final int height = tableTop + (scales.size() + 1) * TABLE_ROW_HEIGHT + 26;
        svg.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"").append(CHART_WIDTH)
                .append("\" height=\"").append(height)
                .append("\" viewBox=\"0 0 ")
                .append(CHART_WIDTH).append(' ').append(height)
                .append("\" font-family=\"Menlo, Consolas, monospace\">\n")
                .append("<rect x=\"0\" y=\"0\" width=\"").append(CHART_WIDTH).append("\" height=\"")
                .append(height).append("\" fill=\"#ffffff\"/>\n");
        svg.append("<text x=\"").append(CHART_LEFT).append("\" y=\"28\" font-size=\"16\">")
                .append(escapeXml(className)).append(" 单次调用耗时曲线</text>\n");
        svg.append("<text x=\"").append(CHART_LEFT).append("\" y=\"48\" font-size=\"11\" fill=\"#666666\">纵轴对数刻度（")
                .append(escapeXml(resolveUnits(byMethod))).append("），")
                .append(numericX ? "横轴为体积预算分值（升序）" : "横轴按规模点等距")
                .append("；折线断开的规模点表示不可测或缺测</text>\n");

        // 图例：配色与基准方法名一一对应，一行放不下自动换行
        int legendX = CHART_LEFT;
        int legendY = 76;
        for (int index = 0; index < methods.size(); index++) {
            final String method = methods.get(index);
            final String color = CHART_COLORS.get(index % CHART_COLORS.size());
            final int entryWidth = method.length() * 8 + 46;
            if (legendX > CHART_LEFT && legendX + entryWidth > CHART_RIGHT) {
                legendX = CHART_LEFT;
                legendY += 18;
            }
            svg.append("<line x1=\"").append(legendX).append("\" y1=\"").append(legendY - 4)
                    .append("\" x2=\"").append(legendX + 26).append("\" y2=\"").append(legendY - 4)
                    .append("\" stroke=\"").append(color).append("\" stroke-width=\"3\"/>\n");
            svg.append("<text x=\"").append(legendX + 32).append("\" y=\"").append(legendY)
                    .append("\" font-size=\"12\" fill=\"#333333\">").append(escapeXml(method)).append("</text>\n");
            legendX += entryWidth;
        }

        // 坐标轴与整十倍刻度
        svg.append("<line x1=\"").append(CHART_LEFT).append("\" y1=\"").append(CHART_TOP)
                .append("\" x2=\"").append(CHART_LEFT).append("\" y2=\"").append(CHART_BOTTOM)
                .append("\" stroke=\"#999999\"/>\n");
        svg.append("<line x1=\"").append(CHART_LEFT).append("\" y1=\"").append(CHART_BOTTOM)
                .append("\" x2=\"").append(CHART_RIGHT).append("\" y2=\"").append(CHART_BOTTOM)
                .append("\" stroke=\"#999999\"/>\n");
        for (int decade = (int) Math.ceil(lo); decade <= Math.floor(hi); decade++) {
            final int y = chartY(decade, lo, hi);
            svg.append("<line x1=\"").append(CHART_LEFT).append("\" y1=\"").append(y)
                    .append("\" x2=\"").append(CHART_RIGHT).append("\" y2=\"").append(y)
                    .append("\" stroke=\"#eeeeee\"/>\n");
            svg.append("<text x=\"").append(CHART_LEFT - 10).append("\" y=\"").append(y + 4)
                    .append("\" font-size=\"11\" fill=\"#666666\" text-anchor=\"end\">")
                    .append(decadeLabel(decade)).append("</text>\n");
        }
        if (numericX) {
            // 分值横轴：等距取五档刻度，标签按分值实际大小写，避免用规模点下标冒充坐标
            for (int tick = 0; tick <= 4; tick++) {
                final double value = xMin + (xMax - xMin) * tick / 4D;
                final int x = xMax == xMin ? (CHART_LEFT + CHART_RIGHT) / 2
                        : (int) Math.round(CHART_LEFT + (value - xMin) / (xMax - xMin) * (CHART_RIGHT - CHART_LEFT));
                svg.append("<line x1=\"").append(x).append("\" y1=\"").append(CHART_BOTTOM)
                        .append("\" x2=\"").append(x).append("\" y2=\"").append(CHART_BOTTOM + 5)
                        .append("\" stroke=\"#999999\"/>\n");
                svg.append("<text x=\"").append(x).append("\" y=\"").append(CHART_BOTTOM + 18)
                        .append("\" font-size=\"11\" fill=\"#444444\" text-anchor=\"middle\">")
                        .append(String.format(Locale.ROOT, "%.3f", value)).append("</text>\n");
            }
        } else {
            for (int index = 0; index < scales.size(); index++) {
                final int x = chartX(index, scales.size());
                svg.append("<line x1=\"").append(x).append("\" y1=\"").append(CHART_BOTTOM)
                        .append("\" x2=\"").append(x).append("\" y2=\"").append(CHART_BOTTOM + 5)
                        .append("\" stroke=\"#999999\"/>\n");
                // 规模点密集，横标签旋转避免互相压字
                svg.append("<text x=\"0\" y=\"0\" font-size=\"11\" fill=\"#444444\" text-anchor=\"end\" transform=\"translate(")
                        .append(x).append(',').append(CHART_BOTTOM + 18).append(") rotate(-40)\">")
                        .append(escapeXml(scales.get(index))).append("</text>\n");
            }
        }

        for (int methodIndex = 0; methodIndex < methods.size(); methodIndex++) {
            final String color = CHART_COLORS.get(methodIndex % CHART_COLORS.size());
            final double[] column = logScores.get(methodIndex);
            final List<String> segment = new ArrayList<>();
            for (int index = 0; index < column.length; index++) {
                if (Double.isNaN(column[index])) {
                    appendPolyline(svg, segment, color);
                    segment.clear();
                    continue;
                }
                final int x = chartScaleX(scales, index, scaleScores, numericX, xMin, xMax);
                final int y = chartY(column[index], lo, hi);
                segment.add(x + "," + y);
                // 透明描边把命中区域扩到 6px，2.5px 的可见点太难点；原生 <title> 提供悬浮数值，不引外部脚本
                final Row row = byMethod.get(methods.get(methodIndex)).get(scales.get(index));
                svg.append("<circle cx=\"").append(x).append("\" cy=\"").append(y)
                        .append("\" r=\"2.5\" fill=\"").append(color)
                        .append("\" stroke=\"transparent\" stroke-width=\"6\"><title>")
                        .append(escapeXml(pointTooltip(methods.get(methodIndex), scales.get(index),
                                scaleScores, numericX, row)))
                        .append("</title></circle>\n");
            }
            appendPolyline(svg, segment, color);
        }
        // 数值表：图上只有刻度，逐点分值与耗时在这里列出，避免给每个点标数值把折线压乱
        final int labelWidth = 70;
        final int scoreWidth = 70;
        final int columnWidth = (CHART_RIGHT - CHART_LEFT - labelWidth - scoreWidth) / methods.size();
        final int methodX = CHART_LEFT + labelWidth + scoreWidth;
        svg.append("<text x=\"").append(CHART_LEFT).append("\" y=\"").append(tableTop + 12)
                .append("\" font-size=\"11\" fill=\"#666666\">规模点</text>\n");
        svg.append("<text x=\"").append(CHART_LEFT + labelWidth).append("\" y=\"").append(tableTop + 12)
                .append("\" font-size=\"11\" fill=\"#666666\">分值</text>\n");
        for (int methodIndex = 0; methodIndex < methods.size(); methodIndex++) {
            svg.append("<text x=\"").append(methodX + methodIndex * columnWidth)
                    .append("\" y=\"").append(tableTop + 12).append("\" font-size=\"11\" fill=\"")
                    .append(CHART_COLORS.get(methodIndex % CHART_COLORS.size())).append("\">")
                    .append(escapeXml(methods.get(methodIndex))).append("</text>\n");
        }
        for (int index = 0; index < scales.size(); index++) {
            final int rowY = tableTop + (index + 1) * TABLE_ROW_HEIGHT + 12;
            svg.append("<text x=\"").append(CHART_LEFT).append("\" y=\"").append(rowY)
                    .append("\" font-size=\"11\" fill=\"#444444\">")
                    .append(escapeXml(scales.get(index))).append("</text>\n");
            // 没有分值口径的基准（字段域）分值列留占位符，不用规模点冒充分值
            final String scoreText = numericX
                    ? String.format(Locale.ROOT, "%.3f", scaleScores.get(scales.get(index))) : NOT_AVAILABLE;
            svg.append("<text x=\"").append(CHART_LEFT + labelWidth).append("\" y=\"").append(rowY)
                    .append("\" font-size=\"11\" fill=\"#444444\">").append(scoreText).append("</text>\n");
            for (int methodIndex = 0; methodIndex < methods.size(); methodIndex++) {
                final Row row = byMethod.get(methods.get(methodIndex)).get(scales.get(index));
                svg.append("<text x=\"").append(methodX + methodIndex * columnWidth)
                        .append("\" y=\"").append(rowY).append("\" font-size=\"11\" fill=\"#333333\">")
                        .append(escapeXml(tableCell(row))).append("</text>\n");
            }
        }
        // 底部注脚：绝对耗时随机器与并发度变化，图表离开跑分环境就没有可比性
        svg.append("<text x=\"").append(CHART_LEFT).append("\" y=\"").append(height - 14)
                .append("\" font-size=\"11\" fill=\"#888888\">跑分环境：").append(escapeXml(cpu)).append("</text>\n");
        svg.append("</svg>\n");

        final Path chart = outDir.resolve(className + CHART_SUFFIX);
        Files.writeString(chart, svg.toString(), StandardCharsets.UTF_8);
        return chart;
    }

    /**
     * 取一组结果行的耗时单位，用于表头与图表副标题。
     *
     * @param byMethod 方法名 → （规模点 → 结果行）
     * @return 首个非占位符的单位，全为占位符时退回 {@code ns/op}
     */
    private static String resolveUnits(Map<String, Map<String, Row>> byMethod) {
        return byMethod.values().stream().flatMap(rowsByScale -> rowsByScale.values().stream())
                .map(Row::units).filter(value -> !NOT_AVAILABLE.equals(value)).findFirst().orElse("ns/op");
    }

    /**
     * 规模点换算成横坐标：有分值口径时按分值在横轴上的位置排布，否则按等距下标。
     *
     * @param scales      按横轴顺序排列的规模点
     * @param index       规模点下标
     * @param scaleScores 规模点 → 分值
     * @param numericX    是否使用分值横轴
     * @param xMin        横轴分值下界
     * @param xMax        横轴分值上界
     * @return 横坐标（像素）
     */
    private static int chartScaleX(List<String> scales, int index, Map<String, Double> scaleScores,
                                   boolean numericX, double xMin, double xMax) {
        if (!numericX) {
            return chartX(index, scales.size());
        }
        final double value = scaleScores.get(scales.get(index));
        return xMax == xMin ? (CHART_LEFT + CHART_RIGHT) / 2
                : (int) Math.round(CHART_LEFT + (value - xMin) / (xMax - xMin) * (CHART_RIGHT - CHART_LEFT));
    }

    /**
     * 规模点下标换算成绘图区横坐标。
     *
     * @param index 规模点下标
     * @param count 规模点总数
     * @return 横坐标（像素）
     */
    private static int chartX(int index, int count) {
        return count <= 1 ? (CHART_LEFT + CHART_RIGHT) / 2
                : (int) Math.round(CHART_LEFT + (double) index * (CHART_RIGHT - CHART_LEFT) / (count - 1));
    }

    /**
     * 对数刻度值换算成绘图区纵坐标。
     *
     * @param value log10 后的数值
     * @param lo    纵轴下界（log10）
     * @param hi    纵轴上界（log10）
     * @return 纵坐标（像素）
     */
    private static int chartY(double value, double lo, double hi) {
        return (int) Math.round(CHART_BOTTOM - (value - lo) / (hi - lo) * (CHART_BOTTOM - CHART_TOP));
    }

    /**
     * 整十倍刻度写成可读文本，避免科学计数法在小数刻度上误导。
     *
     * @param decade 十的幂次
     * @return 该幂次的十进制写法
     */
    private static String decadeLabel(int decade) {
        if (decade == 0) {
            return "1";
        }
        return decade > 0
                ? "1" + "0".repeat(decade)
                : "0." + "0".repeat(-decade - 1) + "1";
    }

    /**
     * 输出一段连续折线，单点不成线。
     *
     * @param svg     图形内容缓冲
     * @param points  该段的坐标序列
     * @param color   方法配色
     */
    private static void appendPolyline(StringBuilder svg, List<String> points, String color) {
        if (points.size() < 2) {
            return;
        }
        svg.append("<polyline fill=\"none\" stroke=\"").append(color)
                .append("\" stroke-width=\"2\" points=\"").append(String.join(" ", points)).append("\"/>\n");
    }

    /**
     * 转义 SVG 文本里的特殊字符，防止规模点或方法名中的符号破坏图形结构。
     *
     * @param text 待写入的文本
     * @return 转义后的文本
     */
    private static String escapeXml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /**
     * 打印单个基准类的对比表：行是规模点，列是该类下的各基准方法，末尾追加加速比列。
     * <p>
     * 加速比 = 同规模点上回退路径耗时 / 字节码路径耗时，倍数掉向 1 或标 {@code 降级} 的那一档就是拐点。
     *
     * @param className 基准类简名
     * @param byMethod  方法名 → （规模点 → 结果行）
     */
    private static void printClassTable(String className, Map<String, Map<String, Row>> byMethod) {
        System.out.println();
        System.out.println("### " + className);
        final List<String> methods = new ArrayList<>(byMethod.keySet());
        final Set<String> scaleSet = new TreeSet<>(BenchmarkShardParallelRunner::compareScale);
        byMethod.values().forEach(rowsByScale -> scaleSet.addAll(rowsByScale.keySet()));

        // 每个字节码方法找它的回退路径搭档，配不出来的（例如只测单侧的方法）不生成加速比列
        final Map<String, String[]> speedupPair = new LinkedHashMap<>();
        for (String method : methods) {
            final String partner = findFallbackPartner(method, methods);
            if (partner != null) {
                speedupPair.put(pairLabel(method), new String[]{method, partner});
            }
        }

        // 列宽取表头与单元格内容的较大值，保证数字纵向对齐
        final int scaleWidth = Math.max(10, scaleSet.stream().mapToInt(String::length).max().orElse(6) + 4);
        final Map<String, Integer> columnWidth = new HashMap<>();
        for (String method : methods) {
            int width = method.length();
            for (Row row : byMethod.get(method).values()) {
                width = Math.max(width, formatCell(row).length());
            }
            columnWidth.put(method, width + 3);
        }
        for (Map.Entry<String, String[]> entry : speedupPair.entrySet()) {
            int width = entry.getKey().length();
            for (String scale : scaleSet) {
                width = Math.max(width, formatSpeedup(byMethod, entry.getValue(), scale).length());
            }
            columnWidth.put(entry.getKey(), width + 3);
        }
        final String units = resolveUnits(byMethod);

        // Units 列与 JMH 一致：表头写列名，每行写该结果的单位
        final int unitsWidth = Math.max("Units".length(), units.length()) + 2;
        final StringBuilder header = new StringBuilder(String.format("%" + scaleWidth + "s", "规模点"));
        methods.forEach(method -> header.append(String.format("%" + columnWidth.get(method) + "s", method)));
        speedupPair.keySet().forEach(label -> header.append(String.format("%" + columnWidth.get(label) + "s", label)));
        header.append(String.format("%" + unitsWidth + "s", "Units"));
        System.out.println(header);

        for (String scale : scaleSet) {
            final StringBuilder line = new StringBuilder(String.format("%" + scaleWidth + "s", scale));
            for (String method : methods) {
                final Row row = byMethod.get(method).get(scale);
                line.append(String.format("%" + columnWidth.get(method) + "s", row == null ? NOT_AVAILABLE : formatCell(row)));
            }
            for (Map.Entry<String, String[]> entry : speedupPair.entrySet()) {
                line.append(String.format("%" + columnWidth.get(entry.getKey()) + "s",
                        formatSpeedup(byMethod, entry.getValue(), scale)));
            }
            line.append(String.format("%" + unitsWidth + "s", units));
            System.out.println(line);
        }
    }

    /**
     * 找字节码方法对应的回退路径方法。
     *
     * @param method  当前方法名
     * @param methods 该基准类下的全部方法名
     * @return 搭档方法名；当前方法不是字节码路径，或找不到同后缀的回退方法时返回 null
     */
    private static String findFallbackPartner(String method, List<String> methods) {
        if (!method.startsWith(BYTECODE_PREFIX)) {
            return null;
        }
        final String suffix = method.substring(BYTECODE_PREFIX.length());
        for (String candidate : methods) {
            final String prefix = fallbackPrefix(candidate);
            if (prefix != null && candidate.substring(prefix.length()).equalsIgnoreCase(suffix)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * 识别方法名属于哪条回退路径。
     *
     * @param method 方法名
     * @return 命中的路径前缀，非回退路径返回 null
     */
    private static String fallbackPrefix(String method) {
        // methodHandle 同时以 handle 结尾之外的前缀开头，先匹配更长的前缀避免误判
        for (String prefix : FALLBACK_PREFIXES) {
            if (method.startsWith(prefix)) {
                return prefix;
            }
        }
        return null;
    }

    /**
     * 加速比列的表头。
     *
     * @param byteCodeMethod 字节码路径方法名
     * @return 带读写字段后缀的列名，如 {@code 加速比(Get)}；单侧方法为 {@code 加速比}
     */
    private static String pairLabel(String byteCodeMethod) {
        final String suffix = byteCodeMethod.substring(BYTECODE_PREFIX.length());
        return suffix.isEmpty() ? "加速比" : "加速比(" + suffix + ")";
    }

    /**
     * 渲染一个加速比单元格。
     *
     * @param byMethod 方法名 → （规模点 → 结果行）
     * @param pair     成对的方法名，{@code [0]} 是字节码路径，{@code [1]} 是回退路径
     * @param scale    规模点
     * @return 回退路径耗时 / 字节码路径耗时；字节码路径被 generator 降级时返回降级标记，缺行时返回占位符
     */
    private static String formatSpeedup(Map<String, Map<String, Row>> byMethod, String[] pair, String scale) {
        final Map<String, Row> byteCodeRows = byMethod.get(pair[0]);
        final Row byteCode = byteCodeRows == null ? null : byteCodeRows.get(scale);
        if (byteCode == null) {
            return NOT_AVAILABLE;
        }
        final double byteCodeScore = parseScore(byteCode.scoreText());
        if (Double.isNaN(byteCodeScore)) {
            // Score 低于显示精度（JMH 输出 ≈ 10ⁿ）说明 generator 已降级，只剩 null 判断，倍数无意义
            return DEGRADED;
        }
        final Map<String, Row> fallbackRows = byMethod.get(pair[1]);
        final Row fallback = fallbackRows == null ? null : fallbackRows.get(scale);
        if (fallback == null || byteCodeScore <= 0) {
            return NOT_AVAILABLE;
        }
        final double fallbackScore = parseScore(fallback.scoreText());
        return Double.isNaN(fallbackScore) ? NOT_AVAILABLE : String.format("%.2f", fallbackScore / byteCodeScore);
    }

    /**
     * 解析 JMH 的 Score 文本。
     *
     * @param scoreText Score 列原文
     * @return 数值；{@code ≈ 10ⁿ} 之类的近似写法返回 {@link Double#NaN}
     */
    private static double parseScore(String scoreText) {
        try {
            return Double.parseDouble(scoreText);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /**
     * 数据点悬浮提示文本。
     *
     * @param method      方法名
     * @param scale       规模点
     * @param scaleScores 规模点 → 分值
     * @param numericX    是否使用分值横轴，false 时不显示分值
     * @param row         结果行
     * @return 单行提示文本，形如「1000x5 · 分值 1.035 · byteCode 7.000 ± 0.700 ns/op」
     */
    private static String pointTooltip(String method, String scale, Map<String, Double> scaleScores,
                                       boolean numericX, Row row) {
        final StringBuilder text = new StringBuilder(scale);
        if (numericX) {
            text.append(" · 分值 ").append(String.format(Locale.ROOT, "%.3f", scaleScores.get(scale)));
        }
        return text.append(" · ").append(method).append(' ').append(tableCell(row))
                .append(' ').append(row.units()).toString();
    }

    /**
     * 渲染曲线图数值表的单元格。
     *
     * @param row 结果行，该规模点没有数据时为 null
     * @return Score 与 Error 各保留三位小数；Score 解析不出数值（降级后的 {@code ≈ 10ⁿ}）时原样保留；缺测为 {@code -}
     */
    private static String tableCell(Row row) {
        if (row == null) {
            return NOT_AVAILABLE;
        }
        final double score = parseScore(row.scoreText());
        if (Double.isNaN(score)) {
            return row.scoreText();
        }
        final String text = String.format(Locale.ROOT, "%.3f", score);
        if (row.errorText() == null) {
            return text;
        }
        final double error = parseScore(row.errorText());
        return Double.isNaN(error) ? text
                : text + " " + ERROR_TOKEN + " " + String.format(Locale.ROOT, "%.3f", error);
    }

    /**
     * 渲染一个结果单元格。
     *
     * @param row 结果行
     * @return Score 文本，带误差时拼成「Score ± Error」
     */
    private static String formatCell(Row row) {
        return row.errorText() == null ? row.scoreText() : row.scoreText() + " " + ERROR_TOKEN + " " + row.errorText();
    }

    /**
     * 规模点排序：按其中数字序列升序，数字相同再按字典序。
     * <p>
     * 纯字典序会把 {@code 100} 塞到 {@code 20} 前面，曲线读不成。
     *
     * @param left  规模点
     * @param right 规模点
     * @return 比较结果
     */
    private static int compareScale(String left, String right) {
        final List<Integer> leftNumbers = numbers(left);
        final List<Integer> rightNumbers = numbers(right);
        for (int index = 0; index < Math.min(leftNumbers.size(), rightNumbers.size()); index++) {
            final int compare = Integer.compare(leftNumbers.get(index), rightNumbers.get(index));
            if (compare != 0) {
                return compare;
            }
        }
        return left.compareTo(right);
    }

    /**
     * 提取字符串中的全部数字。
     *
     * @param text 规模点文本
     * @return 数字列表，无数字时为空列表
     */
    private static List<Integer> numbers(String text) {
        final List<Integer> values = new ArrayList<>();
        final Matcher matcher = SCALE_NUMBER.matcher(text == null ? "" : text);
        while (matcher.find()) {
            values.add(Integer.parseInt(matcher.group()));
        }
        return values;
    }

    /**
     * 取规模点的主规模，作为调度权重。
     *
     * @param scale 规模点文本
     * @return 首个数字，无数字时为 0
     */
    private static int primarySize(String scale) {
        final List<Integer> values = numbers(scale);
        return values.isEmpty() ? 0 : values.get(0);
    }

    /**
     * 解析并发度。
     *
     * @param jobCount 分片作业总数
     * @return 实际线程数，取配置值与作业数的较小值，且不低于 1
     */
    private static int resolveParallel(int jobCount) {
        final int cores = Runtime.getRuntime().availableProcessors();
        final int configured = Integer.getInteger(PARALLEL_PROPERTY, Math.max(1, cores - 2));
        return Math.max(1, Math.min(configured, jobCount));
    }

    /**
     * 判断是否请求快速档。
     *
     * @return {@code bench.fast} 为 {@code 1} 或 {@code true} 时返回 true
     */
    private static boolean isFastTier() {
        final String value = System.getProperty(FAST_PROPERTY);
        return value != null && ("1".equals(value) || "true".equalsIgnoreCase(value));
    }

    /**
     * 解析分片产物目录。
     * <p>
     * 优先取本类编译产物（或 shaded jar）所在的 {@code <模块>/target/degrade-score}，而不是当前工作目录：
     * IDEA 里工作目录可能是仓库根，产物会被甩到仓库根的 {@code target/} 与模块构建结果分家。
     * 定位不到 {@code target} 祖先目录时退回 {@code <user.dir>/target/degrade-score}。
     *
     * @return 产物目录路径，不存在时由调用方创建
     */
    private static Path resolveOutputDir() {
        final String configured = System.getProperty(OUT_DIR_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        final Path moduleTarget = locateModuleTarget();
        final Path base = moduleTarget != null ? moduleTarget : Path.of(System.getProperty("user.dir"), "target");
        return base.resolve("degrade-score");
    }

    /**
     * 从本类的加载位置回溯，找出 Maven 模块的 {@code target} 目录。
     *
     * @return {@code <模块>/target}；类从非常规位置加载时返回 {@code null}
     */
    private static Path locateModuleTarget() {
        try {
            final var location = BenchmarkShardParallelRunner.class.getProtectionDomain().getCodeSource().getLocation();
            if (location == null) {
                return null;
            }
            Path current = Path.of(location.toURI()).toAbsolutePath();
            // 产物形如 <模块>/target/classes/... 或 <模块>/target/xxx.jar，target 即模块构建目录
            while (current != null && !"target".equals(current.getFileName().toString())) {
                current = current.getParent();
            }
            return current;
        } catch (Exception e) {
            // 定位失败只影响默认目录选择，退回工作目录推导即可，不必中断跑分
            return null;
        }
    }

    /**
     * 取传给子进程的 classpath。
     *
     * @return 本进程的 {@code java.class.path}
     * @throws IOException 该属性为空，或被 IDE 改写成非 classpath 形式
     */
    private static String resolveClasspath() throws IOException {
        final String classpath = System.getProperty("java.class.path");
        if (classpath == null || classpath.isBlank() || classpath.contains(System.lineSeparator())) {
            throw new IOException("无法从 java.class.path 取到可用 classpath，"
                    + "请把 IDEA 运行配置的「缩短命令行 / Shorten command line」改为 JAR manifest 或 none 后重试");
        }
        return classpath;
    }

    /**
     * 定位当前 JDK 的 java 可执行文件，保证子进程与父进程用同一 JDK。
     *
     * @return java 可执行文件路径
     * @throws IOException 文件不存在
     */
    private static String resolveJavaExecutable() throws IOException {
        final String fileName = System.getProperty("os.name", "").toLowerCase().contains("win")
                ? "java.exe" : "java";
        final Path executable = Path.of(System.getProperty("java.home"), "bin", fileName);
        if (!Files.isExecutable(executable)) {
            throw new IOException("找不到 java 可执行文件: " + executable);
        }
        return executable.toString();
    }

    /**
     * 汇总本次跑分实际占用的 CPU：型号、逻辑 CPU 数、分片并发度与档位。
     * <p>
     * 并行分片对绝对耗时的扰动幅度取决于机器核数与同时开跑的分片数，曲线图必须能被追溯到具体跑分环境，
     * 否则两张图的差异分不清来自被测逻辑还是并发压力。JDK 没有跨平台的物理核数 API（17 的
     * {@code OperatingSystemMXBean} 只给 {@code availableProcessors}），因此只报逻辑 CPU 数。
     *
     * @param parallel 实际生效的分片并发度
     * @param fast     是否快速档
     * @return 单行环境说明
     */
    private static String describeCpu(int parallel, boolean fast) {
        final String brand = cpuBrand();
        return (brand == null ? System.getProperty("os.arch", "unknown") : brand)
                + " · " + Runtime.getRuntime().availableProcessors() + " 逻辑 CPU"
                + " · 分片并发 " + parallel
                + (fast ? " · 快速档" : " · 全量档");
    }

    /**
     * 读取 CPU 型号。JDK 没有跨平台的品牌字符串，按平台取最近的数据源，取不到不视为错误。
     *
     * @return CPU 型号；平台无对应来源或读取失败时返回 {@code null}
     */
    private static String cpuBrand() {
        final String osName = System.getProperty("os.name", "").toLowerCase();
        try {
            if (osName.contains("mac")) {
                return runCommand("sysctl", "-n", "machdep.cpu.brand_string");
            }
            if (osName.contains("linux")) {
                // Linux 的型号在 /proc/cpuinfo 的 model name 行，无需起子进程
                return Files.readAllLines(Path.of("/proc/cpuinfo"), StandardCharsets.UTF_8).stream()
                        .map(line -> line.split(":", 2))
                        .filter(parts -> parts.length == 2 && "model name".equals(parts[0].trim()))
                        .map(parts -> parts[1].trim())
                        .findFirst().orElse(null);
            }
            final String identifier = System.getenv("PROCESSOR_IDENTIFIER");
            return identifier == null || identifier.isBlank() ? null : identifier.trim();
        } catch (Exception e) {
            // 型号只是图表注脚，读不到不影响跑分本身
            return null;
        }
    }

    /**
     * 执行一条只读系统命令并取首行输出。
     *
     * @param command 命令与参数
     * @return 首行输出；命令失败、超时或无输出时返回 {@code null}
     * @throws IOException         进程启动失败
     * @throws InterruptedException 等待命令结束被中断
     */
    private static String runCommand(String... command) throws IOException, InterruptedException {
        final Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        // 先读完输出再等退出，避免子进程写满管道缓冲区后卡住
        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (!process.waitFor(5, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return null;
        }
        if (process.exitValue() != 0 || output.isEmpty()) {
            return null;
        }
        final int newline = output.indexOf('\n');
        return newline < 0 ? output : output.substring(0, newline).trim();
    }

    /**
     * 一个分片作业：在指定基准类上只跑一个规模点。
     *
     * @param className   基准类全限定名
     * @param paramName   规模维度字段名，无参数基准为 null
     * @param paramValue  本分片负责的规模点取值，无参数基准为 null
     * @param primarySize 规模点的主规模，用于调度排序
     */
    private record Shard(String className, String paramName, String paramValue, int primarySize) {

        /**
         * 控制台上标识该分片的短标签。
         *
         * @return 形如 {@code FieldInvokerDegradeScoreBenchmark[fieldCount=1000]} 的标签
         */
        String label() {
            return paramName == null ? simpleClassName()
                    : simpleClassName() + "[" + paramName + "=" + paramValue + "]";
        }

        /**
         * 基准类简名，用作合并表的分组标题。
         *
         * @return 去掉包名后的类名
         */
        String simpleClassName() {
            return className.substring(className.lastIndexOf('.') + 1);
        }

        /**
         * 分片产物文件名主干。
         *
         * @return 只含文件名安全字符的字符串
         */
        String fileStem() {
            final String param = paramName == null ? "all" : sanitize(paramName);
            final String value = paramValue == null ? "all" : sanitize(paramValue);
            return simpleClassName() + "." + param + "." + value;
        }

        /**
         * 替换文件名里的分隔符。
         *
         * @param text 原始文本
         * @return 可安全用于文件名的文本
         */
        private static String sanitize(String text) {
            return text.replaceAll("[^A-Za-z0-9._-]", "_");
        }
    }

    /**
     * 从 JMH 输出解析出的一条基准结果。
     *
     * @param benchmarkClass 基准类简名，取自分片作业（JMH 输出里的包名会被缩写，不能反推）
     * @param methodName     基准方法名
     * @param scale          规模点取值，无参数基准为 {@code -}
     * @param scoreText      Score 列原文，保留 JMH 的「≈ 10ⁿ」写法
     * @param errorText      Error 列原文，JMH 未给出误差时为 null
     * @param units          单位，如 {@code ns/op}
     * @param raw            列序未推尽时保留的原始行，完全解析时为 null
     */
    private record Row(String benchmarkClass, String methodName, String scale, String scoreText,
                       String errorText, String units, String raw) {
    }

    /**
     * 单个分片的执行产物。
     *
     * @param shard   对应作业
     * @param rows    解析出的结果行
     * @param millis  该分片墙钟耗时
     * @param failure 异常说明，正常结束为 null
     */
    private record ShardResult(Shard shard, List<Row> rows, long millis, String failure) {
    }
}
