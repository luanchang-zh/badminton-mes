package com.badminton.mes.ops;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.badminton.mes.ops.LogEntryModels.AnalysisResult;
import com.badminton.mes.ops.LogEntryModels.ApiPerfSummary;
import com.badminton.mes.ops.LogEntryModels.ErrorTopSummary;
import com.badminton.mes.ops.LogEntryModels.HttpPerfRecord;
import com.badminton.mes.ops.LogEntryModels.RmiPerfSummary;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.io.FileUtils;

/**
 * 基于 Apache Commons CSV 写出第 8 周智能运维分析的四份规范 CSV 报表。
 */
public class CsvReportWriter {

    public List<File> writeAll(AnalysisResult result, File outDir) throws IOException {
        FileUtils.forceMkdir(outDir);
        File apiCsv = new File(outDir, "api-perf-summary.csv");
        File slowCsv = new File(outDir, "slow-requests.csv");
        File rmiCsv = new File(outDir, "rmi-summary.csv");
        File errCsv = new File(outDir, "error-top.csv");

        writeApiSummary(result.apiSummaries(), apiCsv);
        writeSlowRequests(result.slowRequests(), slowCsv);
        writeRmiSummary(result.rmiSummaries(), rmiCsv);
        writeErrorTops(result.errorTops(), errCsv);

        return List.of(apiCsv, slowCsv, rmiCsv, errCsv);
    }

    private void writeApiSummary(List<ApiPerfSummary> items, File target) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader("method", "endpoint", "count", "success_count", "client_4xx", "server_5xx",
                        "error_rate_pct", "qps", "avg_ms", "p50_ms", "p95_ms", "p99_ms", "max_ms")
                .build();
        try (CSVPrinter printer = openPrinter(target, format)) {
            for (ApiPerfSummary item : items) {
                printer.printRecord(
                        item.method(),
                        item.endpoint(),
                        item.count(),
                        item.successCount(),
                        item.clientErrorCount(),
                        item.serverErrorCount(),
                        item.errorRatePct(),
                        item.qps(),
                        item.avgMs(),
                        item.p50Ms(),
                        item.p95Ms(),
                        item.p99Ms(),
                        item.maxMs()
                );
            }
        }
    }

    private void writeSlowRequests(List<HttpPerfRecord> items, File target) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader("timestamp", "trace_id", "user_id", "method", "raw_uri", "normalized_uri", "status", "duration_ms")
                .build();
        try (CSVPrinter printer = openPrinter(target, format)) {
            for (HttpPerfRecord item : items) {
                printer.printRecord(
                        LogLineParser.TS_FORMATTER.format(item.timestamp()),
                        item.traceId(),
                        item.userId(),
                        item.method(),
                        item.rawUri(),
                        item.normalizedUri(),
                        item.status(),
                        item.durationMs()
                );
            }
        }
    }

    private void writeRmiSummary(List<RmiPerfSummary> items, File target) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader("interface", "method", "total_count", "ok_count", "err_count", "avg_ms", "p95_ms", "max_ms")
                .build();
        try (CSVPrinter printer = openPrinter(target, format)) {
            for (RmiPerfSummary item : items) {
                printer.printRecord(
                        item.interfaceName(),
                        item.methodName(),
                        item.totalCount(),
                        item.okCount(),
                        item.errCount(),
                        item.avgMs(),
                        item.p95Ms(),
                        item.maxMs()
                );
            }
        }
    }

    private void writeErrorTops(List<ErrorTopSummary> items, File target) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader("level", "logger", "message_pattern", "occurrences", "first_seen", "last_seen", "sample_trace_id")
                .build();
        try (CSVPrinter printer = openPrinter(target, format)) {
            for (ErrorTopSummary item : items) {
                printer.printRecord(
                        item.level(),
                        item.logger(),
                        item.messagePattern(),
                        item.occurrences(),
                        LogLineParser.TS_FORMATTER.format(item.firstSeen()),
                        LogLineParser.TS_FORMATTER.format(item.lastSeen()),
                        item.sampleTraceId()
                );
            }
        }
    }

    private CSVPrinter openPrinter(File target, CSVFormat format) throws IOException {
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(target), StandardCharsets.UTF_8));
        return new CSVPrinter(writer, format);
    }
}
