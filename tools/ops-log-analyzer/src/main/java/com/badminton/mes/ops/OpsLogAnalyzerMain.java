package com.badminton.mes.ops;

import java.io.File;
import java.io.IOException;
import java.util.List;

import com.badminton.mes.ops.LogEntryModels.AnalysisResult;
import com.badminton.mes.ops.LogEntryModels.ApiPerfSummary;
import com.badminton.mes.ops.LogEntryModels.ErrorTopSummary;
import com.badminton.mes.ops.LogEntryModels.RmiPerfSummary;

/**
 * 第 8 周智能运维 Log4j2 日志分析 CLI 入口。
 *
 * <p>用法：
 * {@code java -jar ops-log-analyzer.jar --log-dir <日志目录> --out <输出目录> [--slow-ms 200] [--top 10]}
 */
public final class OpsLogAnalyzerMain {

    private OpsLogAnalyzerMain() {
    }

    public static void main(String[] args) throws IOException {
        File logDir = null;
        File outDir = null;
        long slowMs = 200L;
        int topLimit = 10;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--log-dir" -> logDir = new File(requireValue(args, ++i, "--log-dir"));
                case "--out" -> outDir = new File(requireValue(args, ++i, "--out"));
                case "--slow-ms" -> slowMs = Long.parseLong(requireValue(args, ++i, "--slow-ms"));
                case "--top" -> topLimit = Integer.parseInt(requireValue(args, ++i, "--top"));
                case "--help", "-h" -> {
                    printUsage();
                    return;
                }
                default -> throw new IllegalArgumentException("未知参数: " + args[i]);
            }
        }

        if (logDir == null || outDir == null) {
            printUsage();
            System.exit(2);
            return;
        }

        OpsLogAnalyzerService service = new OpsLogAnalyzerService();
        AnalysisResult result = service.analyze(logDir, slowMs, topLimit);
        List<File> written = new CsvReportWriter().writeAll(result, outDir);

        printSummary(result, written);
    }

    private static String requireValue(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("参数缺少值: " + flag);
        }
        return args[index];
    }

    private static void printUsage() {
        System.out.println("用法: java -jar ops-log-analyzer.jar --log-dir <dir> --out <dir> [--slow-ms 200] [--top 10]");
    }

    private static void printSummary(AnalysisResult result, List<File> written) {
        System.out.println("============================================================");
        System.out.println("Log4j2 智能运维日志分析报告");
        System.out.println("============================================================");
        System.out.printf("扫描文件数: %d | 总行数: %d | HTTP请求数: %d | HTTP错误(>=400): %d (%.2f%%)%n",
                result.scannedFiles(), result.totalLines(), result.totalHttpRequests(),
                result.totalHttpErrors(), result.httpErrorRatePct());
        System.out.printf("时间范围: %s ~ %s | 慢请求阈值: >= %d ms (命中 %d 条)%n",
                result.earliestTime() == null ? "-" : LogLineParser.TS_FORMATTER.format(result.earliestTime()),
                result.latestTime() == null ? "-" : LogLineParser.TS_FORMATTER.format(result.latestTime()),
                result.slowThresholdMs(),
                result.slowRequests().size());

        System.out.println("\n[Top 接口耗时排名（按 P95 降序）]");
        result.apiSummaries().stream().limit(10).forEach((ApiPerfSummary api) ->
                System.out.printf("  %-6s %-42s cnt=%-5d avg=%6.1fms p95=%4dms p99=%4dms max=%4dms err=%.2f%%%n",
                        api.method(), api.endpoint(), api.count(), api.avgMs(),
                        api.p95Ms(), api.p99Ms(), api.maxMs(), api.errorRatePct()));

        if (!result.rmiSummaries().isEmpty()) {
            System.out.println("\n[RMI 远程调用统计]");
            for (RmiPerfSummary rmi : result.rmiSummaries()) {
                System.out.printf("  %s#%s total=%d ok=%d err=%d avg=%.2fms p95=%dms max=%dms%n",
                        rmi.interfaceName(), rmi.methodName(), rmi.totalCount(),
                        rmi.okCount(), rmi.errCount(), rmi.avgMs(), rmi.p95Ms(), rmi.maxMs());
            }
        }

        if (!result.errorTops().isEmpty()) {
            System.out.println("\n[WARN / ERROR 高频问题 TOP]");
            for (ErrorTopSummary err : result.errorTops()) {
                System.out.printf("  [%-5s x%-3d] %s | %s (trace=%s)%n",
                        err.level(), err.occurrences(), err.logger(), err.messagePattern(), err.sampleTraceId());
            }
        }

        System.out.println("\n[已输出 CSV 报表]");
        for (File f : written) {
            System.out.println("  " + f.getAbsolutePath());
        }
    }
}
