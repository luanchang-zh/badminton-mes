package com.badminton.mes.ops;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import com.badminton.mes.ops.LogEntryModels.AnalysisResult;
import com.badminton.mes.ops.LogEntryModels.ApiPerfSummary;
import com.badminton.mes.ops.LogEntryModels.ErrorLogRecord;
import com.badminton.mes.ops.LogEntryModels.ErrorTopSummary;
import com.badminton.mes.ops.LogEntryModels.HttpPerfRecord;
import com.badminton.mes.ops.LogEntryModels.RmiPerfRecord;
import com.badminton.mes.ops.LogEntryModels.RmiPerfSummary;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.io.LineIterator;

/**
 * 扫描 Log4j2 日志目录（含 {@code archive/*.log.gz}），汇总 HTTP 接口性能、慢请求、RMI 调用与异常 TOP。
 */
public class OpsLogAnalyzerService {

    public AnalysisResult analyze(File logDir, long slowThresholdMs, int topLimit) throws IOException {
        if (logDir == null || !logDir.isDirectory()) {
            throw new IllegalArgumentException("日志目录不存在: " + logDir);
        }

        Collection<File> files = FileUtils.listFiles(logDir, new String[]{"log", "gz"}, true);
        List<File> sortedFiles = new ArrayList<>(files);
        sortedFiles.sort(Comparator.comparing(File::getAbsolutePath));

        List<HttpPerfRecord> httpRecords = new ArrayList<>();
        List<RmiPerfRecord> rmiRecords = new ArrayList<>();
        List<ErrorLogRecord> errorRecords = new ArrayList<>();
        Set<String> seenErrors = new HashSet<>();

        long totalLines = 0;
        LocalDateTime earliest = null;
        LocalDateTime latest = null;

        for (File file : sortedFiles) {
            List<String> lines = readLines(file);
            for (String line : lines) {
                totalLines++;
                Optional<HttpPerfRecord> http = LogLineParser.parseHttpPerf(line);
                if (http.isPresent()) {
                    HttpPerfRecord rec = http.get();
                    httpRecords.add(rec);
                    earliest = minTime(earliest, rec.timestamp());
                    latest = maxTime(latest, rec.timestamp());
                    continue;
                }
                Optional<RmiPerfRecord> rmi = LogLineParser.parseRmiPerf(line);
                if (rmi.isPresent()) {
                    RmiPerfRecord rec = rmi.get();
                    rmiRecords.add(rec);
                    earliest = minTime(earliest, rec.timestamp());
                    latest = maxTime(latest, rec.timestamp());
                    continue;
                }
                Optional<ErrorLogRecord> err = LogLineParser.parseWarningOrError(line);
                if (err.isPresent()) {
                    ErrorLogRecord rec = err.get();
                    earliest = minTime(earliest, rec.timestamp());
                    latest = maxTime(latest, rec.timestamp());
                    String dedupKey = rec.timestamp() + "|" + rec.level() + "|" + rec.thread()
                            + "|" + rec.traceId() + "|" + rec.logger() + "|" + rec.message();
                    if (seenErrors.add(dedupKey)) {
                        errorRecords.add(rec);
                    }
                }
            }
        }

        double windowSeconds = computeWindowSeconds(earliest, latest);
        List<ApiPerfSummary> apiSummaries = summarizeApis(httpRecords, windowSeconds);
        List<HttpPerfRecord> slowRequests = httpRecords.stream()
                .filter(r -> r.durationMs() >= slowThresholdMs)
                .sorted(Comparator.comparingLong(HttpPerfRecord::durationMs).reversed()
                        .thenComparing(HttpPerfRecord::timestamp))
                .toList();
        List<RmiPerfSummary> rmiSummaries = summarizeRmi(rmiRecords);
        List<ErrorTopSummary> errorTops = summarizeErrors(errorRecords, topLimit);

        long totalHttp = httpRecords.size();
        long totalHttpErrors = httpRecords.stream().filter(r -> r.status() >= 400).count();
        double errorRatePct = totalHttp == 0 ? 0.0 : (totalHttpErrors * 100.0 / totalHttp);

        return new AnalysisResult(
                sortedFiles.size(),
                totalLines,
                totalHttp,
                totalHttpErrors,
                round2(errorRatePct),
                slowThresholdMs,
                earliest,
                latest,
                apiSummaries,
                slowRequests,
                rmiSummaries,
                errorTops
        );
    }

    private List<String> readLines(File file) throws IOException {
        if (file.getName().endsWith(".gz")) {
            try (FileInputStream fis = new FileInputStream(file);
                 GZIPInputStream gzis = new GZIPInputStream(fis);
                 BufferedReader reader = IOUtils.buffer(new InputStreamReader(gzis, StandardCharsets.UTF_8))) {
                return IOUtils.readLines(reader);
            }
        }
        List<String> lines = new ArrayList<>();
        try (LineIterator it = FileUtils.lineIterator(file, StandardCharsets.UTF_8.name())) {
            while (it.hasNext()) {
                lines.add(it.nextLine());
            }
        }
        return lines;
    }

    private List<ApiPerfSummary> summarizeApis(List<HttpPerfRecord> records, double windowSeconds) {
        Map<String, List<HttpPerfRecord>> grouped = new LinkedHashMap<>();
        for (HttpPerfRecord rec : records) {
            String key = rec.method() + " " + rec.normalizedUri();
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(rec);
        }

        List<ApiPerfSummary> summaries = new ArrayList<>();
        for (List<HttpPerfRecord> bucket : grouped.values()) {
            HttpPerfRecord sample = bucket.get(0);
            long count = bucket.size();
            long ok = 0;
            long err4xx = 0;
            long err5xx = 0;
            long sumMs = 0;
            List<Long> durations = new ArrayList<>(bucket.size());
            for (HttpPerfRecord r : bucket) {
                if (r.status() >= 500) {
                    err5xx++;
                } else if (r.status() >= 400) {
                    err4xx++;
                } else {
                    ok++;
                }
                sumMs += r.durationMs();
                durations.add(r.durationMs());
            }
            Collections.sort(durations);
            double errorRate = ((err4xx + err5xx) * 100.0) / count;
            double qps = count / windowSeconds;
            summaries.add(new ApiPerfSummary(
                    sample.method(),
                    sample.normalizedUri(),
                    count,
                    ok,
                    err4xx,
                    err5xx,
                    round2(errorRate),
                    round2(qps),
                    round2((double) sumMs / count),
                    percentile(durations, 50),
                    percentile(durations, 95),
                    percentile(durations, 99),
                    durations.get(durations.size() - 1)
            ));
        }

        summaries.sort(Comparator.comparingLong(ApiPerfSummary::p95Ms).reversed()
                .thenComparing(Comparator.comparingLong(ApiPerfSummary::count).reversed()));
        return summaries;
    }

    private List<RmiPerfSummary> summarizeRmi(List<RmiPerfRecord> records) {
        Map<String, List<RmiPerfRecord>> grouped = new LinkedHashMap<>();
        for (RmiPerfRecord rec : records) {
            String key = rec.interfaceName() + "#" + rec.methodName();
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(rec);
        }

        List<RmiPerfSummary> list = new ArrayList<>();
        for (List<RmiPerfRecord> bucket : grouped.values()) {
            RmiPerfRecord first = bucket.get(0);
            long ok = bucket.stream().filter(r -> "OK".equalsIgnoreCase(r.status())).count();
            long err = bucket.size() - ok;
            List<Long> durations = bucket.stream().map(RmiPerfRecord::durationMs).sorted().toList();
            double avg = durations.stream().mapToLong(Long::longValue).average().orElse(0.0);
            list.add(new RmiPerfSummary(
                    first.interfaceName(),
                    first.methodName(),
                    bucket.size(),
                    ok,
                    err,
                    round2(avg),
                    percentile(durations, 95),
                    durations.get(durations.size() - 1)
            ));
        }
        list.sort(Comparator.comparingLong(RmiPerfSummary::totalCount).reversed());
        return list;
    }

    private List<ErrorTopSummary> summarizeErrors(List<ErrorLogRecord> records, int topLimit) {
        Map<String, List<ErrorLogRecord>> grouped = new HashMap<>();
        for (ErrorLogRecord rec : records) {
            String key = rec.level() + "|" + rec.logger() + "|" + rec.normalizedMessage();
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(rec);
        }

        List<ErrorTopSummary> tops = new ArrayList<>();
        for (List<ErrorLogRecord> bucket : grouped.values()) {
            bucket.sort(Comparator.comparing(ErrorLogRecord::timestamp));
            ErrorLogRecord first = bucket.get(0);
            ErrorLogRecord last = bucket.get(bucket.size() - 1);
            String trace = bucket.stream()
                    .map(ErrorLogRecord::traceId)
                    .filter(t -> t != null && !t.isBlank())
                    .findFirst()
                    .orElse("-");
            tops.add(new ErrorTopSummary(
                    first.level(),
                    first.logger(),
                    first.normalizedMessage(),
                    bucket.size(),
                    first.timestamp(),
                    last.timestamp(),
                    trace
            ));
        }
        tops.sort(Comparator.comparingLong(ErrorTopSummary::occurrences).reversed()
                .thenComparing(ErrorTopSummary::level));
        return tops.size() > topLimit ? tops.subList(0, topLimit) : tops;
    }

    static long percentile(List<Long> sortedValues, int pct) {
        if (sortedValues.isEmpty()) {
            return 0L;
        }
        int idx = (int) Math.ceil((pct / 100.0) * sortedValues.size()) - 1;
        int clamped = Math.max(0, Math.min(idx, sortedValues.size() - 1));
        return sortedValues.get(clamped);
    }

    private static double computeWindowSeconds(LocalDateTime earliest, LocalDateTime latest) {
        if (earliest == null || latest == null) {
            return 1.0;
        }
        long millis = Duration.between(earliest, latest).toMillis();
        return Math.max(1.0, millis / 1000.0);
    }

    private static LocalDateTime minTime(LocalDateTime a, LocalDateTime b) {
        if (a == null) {
            return b;
        }
        return b != null && b.isBefore(a) ? b : a;
    }

    private static LocalDateTime maxTime(LocalDateTime a, LocalDateTime b) {
        if (a == null) {
            return b;
        }
        return b != null && b.isAfter(a) ? b : a;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
