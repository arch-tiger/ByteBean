package com.github.archtiger.bytebean.benchmarks.core;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 解析 JMH plain text 输出，生成横向对比折线图 HTML。
 * <p>
 * 零依赖方案：直接读取 Runner 输出的 plain text 文件（.csv 后缀），
 * 提取末尾 Summary 表格中的 benchmark 方法名与 Score，按领域（Field / Method / Constructor）
 * 聚合后，生成内嵌 ECharts CDN 的 HTML 折线图。浏览器打开即可看到交互式横向对比。
 *
 * @author ByteBean Dev
 */
public final class BenchmarkChartGenerator {

    /** Summary 表头识别行：找到这行后开始解析后续数据行。 */
    private static final String SUMMARY_HEADER_KEYWORD = "Benchmark";

    /** 解析 Summary 数据行：类名.方法名 + avgt + Cnt + Score + Error + Units。 */
    private static final Pattern SUMMARY_ROW =
            Pattern.compile("^(\\w+)\\.([a-zA-Z]+)\\s+avgt\\s+\\d+\\s+([\\d.]+)");

    /** 从文件名提取规模数字：FieldInvoker10Benchmark → 10。 */
    private static final Pattern SCALE_PATTERN = Pattern.compile("(\\d+)Benchmark");

    /** JMH 结果目录下需要排除的文件名关键字（不属于 10/100/200/250 规模序列）。 */
    private static final String EXCLUDE_KEYWORD = "ManyParameter";

    /** 统一颜色表：同一种调用方式在三个领域的折线图里使用相同颜色。 */
    private static final Map<String, String> COLOR_MAP;

    static {
        final Map<String, String> m = new HashMap<>();
        m.put("direct", "#3366ff");
        m.put("reflect", "#ff9933");
        m.put("hutool", "#9966ff");
        m.put("varHandle", "#00cccc");
        m.put("methodHandle", "#ff3333");
        m.put("byteBean", "#33cc33");
        // ConstructorInvoker 用 reflection 代替 reflect
        m.put("reflection", "#ff9933");
        COLOR_MAP = m;
    }

    private BenchmarkChartGenerator() {
    }

    /**
     * 命令行入口：可选传入结果目录路径，无参时使用默认路径。
     * <p>
     * 方便单独跑图表生成——跑完 benchmark 不想再启动 Runner，
     * 直接用本方法解析现有 csv 即可。
     *
     * @param args 可选：第一个参数为结果目录路径；缺省时使用默认路径
     * @throws IOException 目录读取或文件写入失败
     */
    public static void main(String[] args) throws IOException {
        final String resultDir = args.length > 0
                ? args[0]
                : "bytebean-benchmarks/target/jmh-results/";
        System.out.printf("[INFO] BenchmarkChartGenerator 扫描目录：%s%n", Paths.get(resultDir).toAbsolutePath());
        generate(resultDir);
    }

    /**
     * 扫描指定目录，解析所有 JMH plain text 结果，生成三张领域对比折线图 HTML。
     *
     * @param resultDir JMH 结果目录（相对于项目根，如 "bytebean-benchmarks/target/jmh-results/"）
     * @throws IOException 目录不存在或写文件失败时抛出
     */
    public static void generate(String resultDir) throws IOException {
        final Path dir = Paths.get(resultDir);
        if (!Files.isDirectory(dir)) {
            System.out.printf("[WARN] BenchmarkChartGenerator: 结果目录不存在，跳过 → %s%n", dir.toAbsolutePath());
            return;
        }

        // 按领域收集数据：domain → scale → accessorKind(Get/Set 合并后归一化) → score
        final DomainData fieldData = new DomainData("FieldInvoker", GetSetMode.SPLIT);
        final DomainData methodData = new DomainData("MethodInvoker", GetSetMode.SPLIT);
        final DomainData constructorData = new DomainData("ConstructorInvoker", GetSetMode.NONE);

        try (Stream<Path> files = Files.list(dir)) {
            files.filter(p -> p.toString().endsWith(".csv"))
                 .forEach(csv -> parseOne(csv, fieldData, methodData, constructorData));
        }

        final int total = fieldData.fileCount + methodData.fileCount + constructorData.fileCount;
        if (total == 0) {
            System.out.println("[WARN] BenchmarkChartGenerator: 目录下没有可解析的结果文件");
            return;
        }

        // 生成三张 HTML 到同一目录
        final String outDir = dir.toString();
        final String f1 = fieldData.writeHtml(outDir + "/field-comparison.html");
        final String f2 = methodData.writeHtml(outDir + "/method-comparison.html");
        final String f3 = constructorData.writeHtml(outDir + "/constructor-comparison.html");

        System.out.printf("[INFO] 折线图已生成：%n  %s%n  %s%n  %s%n", f1, f2, f3);
    }

    /**
     * 解析单个 plain text 文件，把数据归入对应的 DomainData。
     */
    private static void parseOne(Path csv, DomainData field, DomainData method, DomainData constructor) {
        final String fileName = csv.getFileName().toString();

        // 排除非规模序列文件（如 ManyParameter）
        if (fileName.contains(EXCLUDE_KEYWORD)) {
            return;
        }

        // 识别所属领域
        final DomainData target;
        if (fileName.startsWith("FieldInvoker")) {
            target = field;
        } else if (fileName.startsWith("MethodInvoker")) {
            target = method;
        } else if (fileName.startsWith("ConstructorInvoker")) {
            target = constructor;
        } else {
            return;
        }

        // 提取规模数字
        final Matcher scaleMatcher = SCALE_PATTERN.matcher(fileName);
        if (!scaleMatcher.find()) {
            return;
        }
        final int scale = Integer.parseInt(scaleMatcher.group(1));
        target.fileCount++;

        // 读文件末尾 Summary 表格
        boolean inSummary = false;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Files.newInputStream(csv), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!inSummary) {
                    if (line.startsWith(SUMMARY_HEADER_KEYWORD) && line.contains("Mode") && line.contains("Score")) {
                        inSummary = true;
                    }
                    continue;
                }
                // Summary 里的空行或非数据行 → 结束
                if (line.isBlank() || line.contains("REMEMBER")) {
                    break;
                }
                // Summary 数据行尾部还有「± 误差 单位」，正则只覆盖前缀，必须用 find 而非 matches
                final Matcher m = SUMMARY_ROW.matcher(line.trim());
                if (m.find()) {
                    final String methodName = m.group(2);
                    final double scoreNs = Double.parseDouble(m.group(3));
                    target.put(scale, methodName, scoreNs);
                }
            }
        } catch (IOException e) {
            System.out.printf("[WARN] 解析 %s 失败：%s%n", fileName, e.getMessage());
        }
    }

    // ---------- 领域数据容器 ----------

    /** GetSet 模式决定折线图是否拆成上下两个 subplot。 */
    private enum GetSetMode {
        /** 拆成 Get 子图 + Set 子图（Field / Method）。 */
        SPLIT,
        /** 无 Get/Set 区分，单一折线图（Constructor）。 */
        NONE
    }

    /**
     * 单个领域的解析结果容器。
     * <p>
     * 内部维护 scale → accessorKind → score 的二维结构，
     * 写 HTML 时自动按规模升序排列。
     */
    private static final class DomainData {
        /** 领域名，同时是 HTML 标题前缀。 */
        final String domainName;
        final GetSetMode getSetMode;

        /** scale → (accessorKind → score)，accessorKind 是归一化后的 key。 */
        final TreeMap<Integer, Map<String, Double>> data = new TreeMap<>();

        /** 成功解析到的文件数，用于日志。 */
        int fileCount;

        DomainData(String domainName, GetSetMode getSetMode) {
            this.domainName = domainName;
            this.getSetMode = getSetMode;
        }

        void put(int scale, String methodName, double scoreNs) {
            // methodName 归一化：byteBeanGet → (accessor="byteBean", sub="Get")
            // Constructor: direct → (accessor="direct", sub="")
            final String accessor;
            final String sub;
            switch (getSetMode) {
                case SPLIT: {
                    // 以 Get / Set 结尾，拆出 accessor 和 sub
                    if (methodName.endsWith("Get")) {
                        accessor = methodName.substring(0, methodName.length() - 3);
                        sub = "Get";
                    } else if (methodName.endsWith("Set")) {
                        accessor = methodName.substring(0, methodName.length() - 3);
                        sub = "Set";
                    } else {
                        return; // 不属于 Get/Set 拆分模式，跳过
                    }
                    break;
                }
                case NONE: {
                    accessor = methodName;
                    sub = "";
                    break;
                }
                default:
                    return;
            }

            final String key = sub.isEmpty() ? accessor : accessor + ":" + sub;
            data.computeIfAbsent(scale, k -> new HashMap<>()).put(key, scoreNs);
        }

        /**
         * 生成 ECharts HTML 到指定路径。
         *
         * @param outPath 输出文件路径
         * @return 绝对路径（用于日志）
         */
        String writeHtml(String outPath) throws IOException {
            // 所有 scale 升序
            final List<Integer> scales = new ArrayList<>(data.keySet());
            // 所有 accessor 合并（可能同时出现 direct:Get 和 direct:Set）
            final List<String> allKeys = data.values().stream()
                    .flatMap(m -> m.keySet().stream())
                    .distinct()
                    .sorted(Comparator.comparing(
                            // 先按 sub（Get 在前 Set 在后），再按 accessor
                            k -> k.contains(":Get") ? 0 : k.contains(":Set") ? 1 : 2))
                    .toList();

            final String titleSuffix = getSetMode == GetSetMode.SPLIT
                    ? "（Get / Set 分图）" : "";

            // 构建 ECharts series
            final StringBuilder seriesJson = new StringBuilder();
            final StringBuilder legendJson = new StringBuilder();
            boolean firstLegend = true;

            for (int s = 0; s < scales.size(); s++) {
                final int scale = scales.get(s);
                final Map<String, Double> row = data.get(scale);
                // 每个 scale 是一个 subplot 的 x 坐标，这里 series 是按 accessorKind 画的线
            }

            // 换个思路：SPLIT 模式用两个 subplot（top=Get, bottom=Set），每个 subplot 里按 accessorKind 画线
            final StringBuilder echartsOption = new StringBuilder();

            if (getSetMode == GetSetMode.SPLIT) {
                // 按 subplot 构建
                final String[][] subLabels = {{"Get", "ns/op"}, {"Set", "ns/op"}};
                final List<String> accessorKinds = data.values().stream()
                        .flatMap(m -> m.keySet().stream())
                        .filter(k -> k.endsWith(":Get"))
                        .map(k -> k.substring(0, k.length() - 4))
                        .distinct()
                        .sorted()
                        .toList();

                echartsOption.append(buildSplitOption(domainName, scales, accessorKinds, data));
            } else {
                // NONE 模式：单一 subplot
                final List<String> accessorKinds = data.values().stream()
                        .flatMap(m -> m.keySet().stream())
                        .distinct()
                        .sorted()
                        .toList();

                echartsOption.append(buildSingleOption(domainName, scales, accessorKinds, data));
            }

            // 写 HTML
            try (FileWriter w = new FileWriter(outPath)) {
                w.write("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">");
                w.write("<title>" + domainName + " 横向对比</title>");
                w.write("<script src=\"https://cdn.jsdelivr.net/npm/echarts@5.5.1/dist/echarts.min.js\"></script>");
                w.write("<style>body{font-family:-apple-system,Helvetica,Arial,sans-serif;margin:32px;background:#fafafa;}");
                w.write("h1{font-size:20px;color:#333;margin-bottom:4px;}");
                w.write("p.sub{color:#888;font-size:13px;margin-top:0;}");
                w.write("#chart{width:100%;height:640px;background:#fff;border-radius:8px;box-shadow:0 1px 3px rgba(0,0,0,.08);}");
                w.write("</style></head><body>");
                w.write("<h1>" + domainName + " 横面对比折线图" + titleSuffix + "</h1>");
                w.write("<p class=\"sub\">X 轴：Bean 字段规模（N），Y 轴：平均每次调用耗时（ns/op）。"
                        + "点击图例可隐藏/显示曲线。</p>");
                w.write("<div id=\"chart\"></div>");
                w.write("<script>");
                w.write("const chart = echarts.init(document.getElementById('chart'));");
                w.write("chart.setOption(");
                w.write(echartsOption.toString());
                w.write(");");
                w.write("window.addEventListener('resize', () => chart.resize());");
                w.write("</script></body></html>");
            }

            return new File(outPath).getAbsolutePath();
        }

        /**
         * Get/Set 分图模式的 ECharts option：两个 subplot 上下排列，图例共享。
         */
        private String buildSplitOption(String domainName, List<Integer> scales,
                                        List<String> accessorKinds,
                                        TreeMap<Integer, Map<String, Double>> data) {
            final StringBuilder sb = new StringBuilder();
            sb.append("{");
            sb.append("  tooltip:{trigger:'axis'},");
            sb.append("  legend:{data:[");
            for (int i = 0; i < accessorKinds.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append("'").append(accessorKinds.get(i)).append("'");
            }
            sb.append("],top:0,itemGap:16},");
            sb.append("  grid:[");
            sb.append("{left:60,right:30,top:50,height:240},");
            sb.append("{left:60,right:30,top:330,height:240}");
            sb.append("],");
            sb.append("  xAxis:[");
            sb.append("{type:'category',gridIndex:0,data:[");
            for (int i = 0; i < scales.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append("'N=").append(scales.get(i)).append("'");
            }
            sb.append("],axisLabel:{fontSize:12}},");
            sb.append("{type:'category',gridIndex:1,data:[");
            for (int i = 0; i < scales.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append("'N=").append(scales.get(i)).append("'");
            }
            sb.append("],axisLabel:{fontSize:12}}");
            sb.append("],");
            sb.append("  yAxis:[");
            sb.append("{type:'value',gridIndex:0,name:'ns/op',axisLabel:{fontSize:12}},");
            sb.append("{type:'value',gridIndex:1,name:'ns/op',axisLabel:{fontSize:12}}");
            sb.append("],");
            sb.append("  series:[");

            // Get 系列（subplot 0）
            boolean first = true;
            for (String ak : accessorKinds) {
                if (!first) sb.append(",");
                first = false;
                sb.append("{name:'").append(ak).append("',type:'line',xAxisIndex:0,yAxisIndex:0,");
                sb.append("smooth:true,showSymbol:true,");
                sb.append("lineStyle:{width:2},");
                sb.append("itemStyle:{color:'").append(colorOf(ak)).append("'},");
                sb.append("symbolSize:6,");
                sb.append("markLine:{silent:true,data:[]},");
                sb.append("data:[");
                for (int i = 0; i < scales.size(); i++) {
                    if (i > 0) sb.append(",");
                    final Double v = data.get(scales.get(i)).get(ak + ":Get");
                    sb.append(v != null ? String.format("%.3f", v) : "null");
                }
                sb.append("]}");
            }

            // Set 系列（subplot 1）
            for (String ak : accessorKinds) {
                sb.append(",");
                sb.append("{name:'").append(ak).append("',type:'line',xAxisIndex:1,yAxisIndex:1,");
                sb.append("smooth:true,showSymbol:true,");
                sb.append("lineStyle:{width:2,type:'dashed'},");
                sb.append("itemStyle:{color:'").append(colorOf(ak)).append("'},");
                sb.append("symbolSize:6,");
                sb.append("data:[");
                for (int i = 0; i < scales.size(); i++) {
                    if (i > 0) sb.append(",");
                    final Double v = data.get(scales.get(i)).get(ak + ":Set");
                    sb.append(v != null ? String.format("%.3f", v) : "null");
                }
                sb.append("]}");
            }

            sb.append("]");
            sb.append("}");
            return sb.toString();
        }

        /**
         * Constructor 单图模式的 ECharts option。
         */
        private String buildSingleOption(String domainName, List<Integer> scales,
                                         List<String> accessorKinds,
                                         TreeMap<Integer, Map<String, Double>> data) {
            final StringBuilder sb = new StringBuilder();
            sb.append("{");
            sb.append("  tooltip:{trigger:'axis'},");
            sb.append("  legend:{data:[");
            for (int i = 0; i < accessorKinds.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append("'").append(accessorKinds.get(i)).append("'");
            }
            sb.append("],top:0,itemGap:16},");
            sb.append("  grid:{left:70,right:30,top:50,bottom:60},");
            sb.append("  xAxis:{type:'category',data:[");
            for (int i = 0; i < scales.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append("'N=").append(scales.get(i)).append("'");
            }
            sb.append("],axisLabel:{fontSize:12},name:'参数个数 N'},");
            sb.append("  yAxis:{type:'value',name:'ns/op',axisLabel:{fontSize:12}},");
            sb.append("  series:[");
            for (int i = 0; i < accessorKinds.size(); i++) {
                if (i > 0) sb.append(",");
                final String ak = accessorKinds.get(i);
                sb.append("{name:'").append(ak).append("',type:'line',smooth:true,showSymbol:true,");
                sb.append("lineStyle:{width:2},");
                sb.append("itemStyle:{color:'").append(colorOf(ak)).append("'},");
                sb.append("symbolSize:7,");
                sb.append("data:[");
                for (int j = 0; j < scales.size(); j++) {
                    if (j > 0) sb.append(",");
                    final Double v = data.get(scales.get(j)).get(ak);
                    sb.append(v != null ? String.format("%.3f", v) : "null");
                }
                sb.append("]}");
            }
            sb.append("]");
            sb.append("}");
            return sb.toString();
        }
    }

    /**
     * 根据归一化后的 accessor kind 查颜色。未知 key 返回灰色。
     */
    private static String colorOf(String accessor) {
        return COLOR_MAP.getOrDefault(accessor, "#999999");
    }
}
