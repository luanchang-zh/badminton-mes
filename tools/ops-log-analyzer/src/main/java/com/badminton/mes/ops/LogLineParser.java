package com.badminton.mes.ops;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Pattern;

import com.badminton.mes.ops.LogEntryModels.ErrorLogRecord;
import com.badminton.mes.ops.LogEntryModels.HttpPerfRecord;
import com.badminton.mes.ops.LogEntryModels.RmiPerfRecord;

/**
 * 解析 {@code log4j2-spring.xml} 输出的管道符分隔日志（{@code perf.log} / {@code app.log} / {@code error.log}）。
 */
public final class LogLineParser {

    public static final DateTimeFormatter TS_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final Pattern NUMERIC_SEGMENT = Pattern.compile("/\\d+(?=/|$)");
    private static final Pattern UUID_SEGMENT = Pattern.compile("/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}(?=/|$)");

    private LogLineParser() {
    }

    public static Optional<HttpPerfRecord> parseHttpPerf(String line) {
        if (line == null || line.isBlank()) {
            return Optional.empty();
        }
        String[] parts = line.split("\\|", 8);
        if (parts.length != 8 || !"HTTP".equals(parts[3].trim())) {
            return Optional.empty();
        }
        LocalDateTime ts = parseTimestamp(parts[0].trim());
        if (ts == null) {
            return Optional.empty();
        }
        try {
            String traceId = parts[1].trim();
            String userId = parts[2].trim();
            String method = parts[4].trim();
            String rawUri = parts[5].trim();
            int status = Integer.parseInt(parts[6].trim());
            long durationMs = parseDurationMs(parts[7]);
            return Optional.of(new HttpPerfRecord(
                    ts, traceId, userId, method, rawUri, normalizeUri(rawUri), status, durationMs));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    public static Optional<RmiPerfRecord> parseRmiPerf(String line) {
        if (line == null || line.isBlank()) {
            return Optional.empty();
        }
        String[] parts = line.split("\\|", 8);
        if (parts.length != 8 || !"RMI".equals(parts[3].trim())) {
            return Optional.empty();
        }
        LocalDateTime ts = parseTimestamp(parts[0].trim());
        if (ts == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new RmiPerfRecord(
                    ts,
                    parts[1].trim(),
                    parts[2].trim(),
                    parts[4].trim(),
                    parts[5].trim(),
                    parts[6].trim(),
                    parseDurationMs(parts[7])));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    public static Optional<ErrorLogRecord> parseWarningOrError(String line) {
        if (line == null || line.isBlank()) {
            return Optional.empty();
        }
        String[] parts = line.split("\\|", 7);
        if (parts.length < 7) {
            return Optional.empty();
        }
        String level = parts[1].trim();
        if (!"ERROR".equals(level) && !"WARN".equals(level)) {
            return Optional.empty();
        }
        LocalDateTime ts = parseTimestamp(parts[0].trim());
        if (ts == null) {
            return Optional.empty();
        }
        return Optional.of(new ErrorLogRecord(
                ts,
                level,
                parts[2].trim(),
                parts[3].trim(),
                parts[4].trim(),
                parts[5].trim(),
                parts[6].trim()));
    }

    public static String normalizeUri(String rawUri) {
        if (rawUri == null || rawUri.isBlank()) {
            return "/";
        }
        int queryIdx = rawUri.indexOf('?');
        String path = queryIdx >= 0 ? rawUri.substring(0, queryIdx) : rawUri;
        path = UUID_SEGMENT.matcher(path).replaceAll("/{uuid}");
        path = NUMERIC_SEGMENT.matcher(path).replaceAll("/{id}");
        return path;
    }

    private static LocalDateTime parseTimestamp(String text) {
        try {
            return LocalDateTime.parse(text, TS_FORMATTER);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static long parseDurationMs(String raw) {
        String cleaned = raw.trim();
        if (cleaned.endsWith("ms") || cleaned.endsWith("MS")) {
            cleaned = cleaned.substring(0, cleaned.length() - 2).trim();
        }
        return Long.parseLong(cleaned);
    }
}
