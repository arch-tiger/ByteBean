package com.github.archtiger.bytebean.benchmarks.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 把 degrade-score 的 {@code curve.csv} 渲染成可交互的 ECharts 折线图。
 * <p>
 * 与 {@link BenchmarkShardParallelRunner} 输出的静态 SVG 互补：SVG 便于直接嵌入报告，
 * HTML 便于在浏览器里悬停查看具体数值、临时隐藏某条曲线做对比。两者数据源一致，
 * 都来自每次跑分合并后的 {@code curve.csv}，因此可以直接用本类对历史结果重新出图，
 * 不必重跑基准。
 * <p>
 * 输出规则：每个基准类一张 {@code <基准类>.curve.html}，与 {@code <基准类>.curve.svg} 同目录同名并列。
 * 纵轴固定对数刻度——字节码路径降级前后与回退路径能差几个数量级，线性轴看不出拐点；
 * JMH 的近似分值（如 {@code ≈ 10⁻²}）与缺测点在 CSV 里保留原文，本类解析失败按缺失处理，折线断开，
 * 不把「不可测」错误地连成「更快」。
 *
 * @author ByteBean Dev
 */
public final class DegradeCurveHtmlGenerator {

    /** 默认产物目录：与 {@link BenchmarkShardParallelRunner} 的默认 {@code bench.out} 保持一致。 */
    private static final String DEFAULT_DIR = "bytebean-benchmarks/target/degrade-score";

    /** 合并后的曲线数据文件名，由总分片执行器写出。 */
    private static final String CSV_FILE_NAME = "curve.csv";

    /** 交互图文件名后缀，与静态 SVG 的 {@code .curve.svg} 并列。 */
    private static final String HTML_SUFFIX = ".curve.html";

    /** ECharts CDN 地址，与 compare 领域横向对比图使用同一版本。 */
    private static final String ECHARTS_CDN =
            "https://cdn.jsdelivr.net/npm/echarts@5.5.1/dist/echarts.min.js";

    /** 缺测值的占位文本，CSV 中由执行器写入 {@code -}。 */
    private static final String NOT_AVAILABLE = "-";

    /** 规模点中的数字片段，用于按主规模升序排布横轴。 */
    private static final Pattern SCALE_NUMBER = Pattern.compile("\\d+");

    /** 横轴标签超过该数量时倾斜 45 度，避免密集规模点相互重叠。 */
    private static final int LABEL_ROTATE_THRESHOLD = 15;

    private DegradeCurveHtmlGenerator() {
    }

    /**
     * 命令行入口：对已有的 {@code curve.csv} 重新出交互图。
     *
     * @param args 可选：第一个参数为 {@code curve.csv} 路径或包含它的产物目录；缺省使用默认目录
     * @throws IOException 读取 CSV 或写入 HTML 失败
     */
    public static void main(String[] args) throws IOException {
        Path target = args.length > 0 ? Paths.get(args[0]) : Paths.get(DEFAULT_DIR);
        if (Files.isDirectory(target)) {
            target = target.resolve(CSV_FILE_NAME);
        }
        System.out.printf("[INFO] DegradeCurveHtmlGenerator 读取：%s%n", target.toAbsolutePath());
        final List<Path> outputs = generate(target);
        if (outputs.isEmpty()) {
            System.out.println("[WARN] 未生成交互图：没有可解析的曲线数据");
            return;
        }
        System.out.println("[INFO] 交互图已生成：");
        outputs.forEach(path -> System.out.println("  " + path.toAbsolutePath()));
    }

    /**
     * 读取 {@code curve.csv}，按基准类各生成一张交互式 HTML 折线图。
     *
     * @param csvPath 曲线数据文件路径
     * @return 生成的 HTML 路径列表，按基准类顺序排列；无有效数据时返回空列表
     * @throws IOException 读取 CSV 或写入 HTML 失败
     */
    public static List<Path> generate(Path csvPath) throws IOException {
        if (!Files.isRegularFile(csvPath)) {
            System.out.printf("[WARN] 曲线数据文件不存在：%s%n", csvPath.toAbsolutePath());
            return List.of();
        }

        final List<String> lines = Files.readAllLines(csvPath, StandardCharsets.UTF_8);
        // benchmark → method → scale → score；用 LinkedHashMap 保留 CSV 中的基准类与方法顺序
        final Map<String, Map<String, Map<String, Double>>> grouped = new LinkedHashMap<>();
        final Map<String, String> unitsByBenchmark = new LinkedHashMap<>();
        // 跳过表头行；列固定为 benchmark,method,scale,score,error,units
        for (int index = 1; index < lines.size(); index++) {
            final String line = lines.get(index);
            if (line.isBlank()) {
                continue;
            }
            final String[] parts = line.split(",", -1);
            if (parts.length < 4) {
                continue;
            }
            final String benchmark = parts[0].trim();
            final String method = parts[1].trim();
            final String scale = parts[2].trim();
            grouped.computeIfAbsent(benchmark, key -> new LinkedHashMap<>())
                    .computeIfAbsent(method, key -> new TreeMap<>(DegradeCurveHtmlGenerator::compareScale))
                    .put(scale, parseScore(parts[3]));
            if (parts.length >= 6) {
                unitsByBenchmark.putIfAbsent(benchmark, parts[5].trim());
            }
        }

        final List<Path> outputs = new ArrayList<>();
        final Path outDir = csvPath.toAbsolutePath().getParent();
        for (Map.Entry<String, Map<String, Map<String, Double>>> entry : grouped.entrySet()) {
            final Map<String, Map<String, Double>> byMethod = entry.getValue();
            // 全部方法都解析不出数值时无图可画，避免产出空壳页面
            final boolean hasPoint = byMethod.values().stream()
                    .flatMap(byScale -> byScale.values().stream())
                    .anyMatch(score -> score != null);
            if (!hasPoint) {
                continue;
            }
            final String units = unitsByBenchmark.getOrDefault(entry.getKey(), NOT_AVAILABLE);
            final Path html = outDir.resolve(entry.getKey() + HTML_SUFFIX);
            Files.writeString(html, renderHtml(entry.getKey(), byMethod, units), StandardCharsets.UTF_8);
            outputs.add(html);
        }
        return outputs;
    }

    /**
     * 把 Score 列原文解析成数值。
     *
     * @param text Score 列原文，可能是正常小数、JMH 近似写法（{@code ≈ 10⁻²}）或 {@code -}
     * @return 可绘制的正数值；无法解析或非正数返回 {@code null}，由折线断开表示
     */
    private static Double parseScore(String text) {
        try {
            final double value = Double.parseDouble(text.trim());
            return value > 0D ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 比较两个规模点：先按其中数字逐段比较（{@code 10x5} 与 {@code 20x0}），数字相同再按文本兜底。
     *
     * @param left  左规模点
     * @param right 右规模点
     * @return 负数表示 left 在前，正数表示 right 在前，0 表示等价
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
     * @return 按出现顺序排列的数字列表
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
     * 渲染单个基准类的 ECharts 页面。
     *
     * @param benchmark 基准类简名，用作标题与图例区说明
     * @param byMethod  方法名 →（规模点 → 耗时 ns/op，{@code null} 表示不可测）
     * @param units     Score 单位，缺测时退化为 {@code -}
     * @return 完整 HTML 文本
     */
    private static String renderHtml(String benchmark, Map<String, Map<String, Double>> byMethod, String units) {
        final List<String> methods = new ArrayList<>(byMethod.keySet());
        final TreeSet<String> scaleSet = new TreeSet<>(DegradeCurveHtmlGenerator::compareScale);
        byMethod.values().forEach(byScale -> scaleSet.addAll(byScale.keySet()));
        final List<String> scales = new ArrayList<>(scaleSet);

        final StringBuilder option = new StringBuilder();
        option.append("{");
        option.append("title:{text:'").append(jsEscape(benchmark)).append(" 单次调用耗时曲线',");
        option.append("subtext:'纵轴对数刻度（").append(jsEscape(units))
                .append("），横轴按规模点等距；折线断开的规模点表示不可测或缺测',");
        option.append("left:24,top:12,textStyle:{fontSize:16},subtextStyle:{fontSize:12}},");
        option.append("tooltip:{trigger:'axis'},");
        option.append("legend:{data:[");
        for (int index = 0; index < methods.size(); index++) {
            if (index > 0) {
                option.append(",");
            }
            option.append("'").append(jsEscape(methods.get(index))).append("'");
        }
        option.append("],top:64,itemGap:16},");
        option.append("grid:{left:78,right:36,top:104,bottom:")
                .append(scales.size() > LABEL_ROTATE_THRESHOLD ? 100 : 70).append("},");
        option.append("xAxis:{type:'category',data:[");
        for (int index = 0; index < scales.size(); index++) {
            if (index > 0) {
                option.append(",");
            }
            option.append("'").append(jsEscape(scales.get(index))).append("'");
        }
        option.append("],axisLabel:{fontSize:11,rotate:")
                .append(scales.size() > LABEL_ROTATE_THRESHOLD ? 45 : 0).append("}},");
        option.append("yAxis:{type:'log',logBase:10,name:'").append(jsEscape(units))
                .append("',axisLabel:{fontSize:11},nameTextStyle:{fontSize:12}},");
        option.append("series:[");
        for (int methodIndex = 0; methodIndex < methods.size(); methodIndex++) {
            if (methodIndex > 0) {
                option.append(",");
            }
            final String method = methods.get(methodIndex);
            final Map<String, Double> byScale = byMethod.get(method);
            option.append("{name:'").append(jsEscape(method))
                    .append("',type:'line',connectNulls:false,showSymbol:true,symbolSize:5,");
            option.append("lineStyle:{width:2},");
            option.append("itemStyle:{color:'")
                    .append(BenchmarkShardParallelRunner.CHART_COLORS
                            .get(methodIndex % BenchmarkShardParallelRunner.CHART_COLORS.size()))
                    .append("'},");
            option.append("data:[");
            for (int scaleIndex = 0; scaleIndex < scales.size(); scaleIndex++) {
                if (scaleIndex > 0) {
                    option.append(",");
                }
                final Double score = byScale.get(scales.get(scaleIndex));
                option.append(score == null ? "null" : String.format("%.3f", score));
            }
            option.append("]}");
        }
        option.append("]}");

        final StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">");
        html.append("<title>").append(jsEscape(benchmark)).append(" 耗时曲线</title>");
        html.append("<script src=\"").append(ECHARTS_CDN).append("\"></script>");
        html.append("<style>body{font-family:-apple-system,Helvetica,Arial,sans-serif;margin:24px;background:#fafafa;}");
        html.append("#chart{width:100%;height:680px;background:#fff;border-radius:8px;");
        html.append("box-shadow:0 1px 3px rgba(0,0,0,.08);}</style></head><body>");
        html.append("<div id=\"chart\"></div>");
        html.append("<script>const chart = echarts.init(document.getElementById('chart'));");
        html.append("chart.setOption(").append(option).append(");");
        html.append("window.addEventListener('resize', () => chart.resize());");
        html.append("</script></body></html>");
        return html.toString();
    }

    /**
     * 转义单引号包裹的 JavaScript 字符串字面量。
     *
     * @param text 原始文本
     * @return 可安全嵌入单引号字符串的文本
     */
    private static String jsEscape(String text) {
        return text.replace("\\", "\\\\").replace("'", "\\'");
    }
}
