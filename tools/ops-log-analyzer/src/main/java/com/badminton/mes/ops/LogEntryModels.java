package com.badminton.mes.ops;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Log4j2 运维日志分析的数据模型集合。
 */
public final class LogEntryModels {

    private LogEntryModels() {
    }

    public record HttpPerfRecord(
            LocalDateTime timestamp,
            String traceId,
            String userId,
            String method,
            String rawUri,
            String normalizedUri,
            int status,
            long durationMs
    ) {
    }

    public record RmiPerfRecord(
            LocalDateTime timestamp,
            String traceId,
            String userId,
            String interfaceName,
            String methodName,
            String status,
            long durationMs
    ) {
    }

    public record ErrorLogRecord(
            LocalDateTime timestamp,
            String level,
            String thread,
            String traceId,
            String userId,
            String logger,
            String message
    ) {
        public String normalizedMessage() {
            if (message == null || message.isBlank()) {
                return "(empty)";
            }
            String collapsed = message.trim()
                    .replaceAll("\\b\\d{4,}\\b", "{num}")
                    .replaceAll("\\b[0-9a-fA-F]{16,}\\b", "{id}");
            return collapsed.length() > 120 ? collapsed.substring(0, 120) + "..." : collapsed;
        }
    }

    public record ApiPerfSummary(
            String method,
            String endpoint,
            long count,
            long successCount,
            long clientErrorCount,
            long serverErrorCount,
            double errorRatePct,
            double qps,
            double avgMs,
            long p50Ms,
            long p95Ms,
            long p99Ms,
            long maxMs
    ) {
    }

    public record RmiPerfSummary(
            String interfaceName,
            String methodName,
            long totalCount,
            long okCount,
            long errCount,
            double avgMs,
            long p95Ms,
            long maxMs
    ) {
    }

    public record ErrorTopSummary(
            String level,
            String logger,
            String messagePattern,
            long occurrences,
            LocalDateTime firstSeen,
            LocalDateTime lastSeen,
            String sampleTraceId
    ) {
    }

    public record AnalysisResult(
            int scannedFiles,
            long totalLines,
            long totalHttpRequests,
            long totalHttpErrors,
            double httpErrorRatePct,
            long slowThresholdMs,
            LocalDateTime earliestTime,
            LocalDateTime latestTime,
            List<ApiPerfSummary> apiSummaries,
            List<HttpPerfRecord> slowRequests,
            List<RmiPerfSummary> rmiSummaries,
            List<ErrorTopSummary> errorTops
    ) {
    }
}
