package com.badminton.mes.ops;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.GZIPOutputStream;

import com.badminton.mes.ops.LogEntryModels.AnalysisResult;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpsLogAnalyzerTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("解析 perf/error/gz 归档日志并生成 4 份可回读 CSV 报表")
    void analyzesLogsAndWritesReadableCsvReports() throws IOException {
        Path logDir = tempDir.resolve("logs");
        Path archiveDir = logDir.resolve("archive");
        Files.createDirectories(archiveDir);

        Files.writeString(logDir.resolve("perf.log"), String.join("\n",
                "2026-12-13 10:00:01.100|trace-1|1001|HTTP|GET|/api/production/products/3|200|15",
                "2026-12-13 10:00:02.200|trace-2|1001|HTTP|GET|/api/production/products/4|200|240",
                "2026-12-13 10:00:03.300|trace-3|1002|HTTP|POST|/api/wage/settlements/calculate|500|310",
                "2026-12-13 10:00:04.400|trace-4|1002|RMI|WageCalculationRemoteService|calculatePieceRate|OK|18ms"
        ) + "\n", StandardCharsets.UTF_8);

        // 归档 gz 文件也应被扫描并入统计
        try (GZIPOutputStream gz = new GZIPOutputStream(
                new FileOutputStream(archiveDir.resolve("perf-2026-12-12-1.log.gz").toFile()))) {
            gz.write(("2026-12-12 23:59:50.000|trace-0|1001|HTTP|GET|/api/production/products/9|200|45\n")
                    .getBytes(StandardCharsets.UTF_8));
        }

        String errorLine = "2026-12-13 10:00:03.290|ERROR|http-nio-8080-exec-1|trace-3|1002|c.b.m.w.RmiWageStrategy|RMI connection refused for order 998877";
        Files.writeString(logDir.resolve("error.log"), errorLine + "\n", StandardCharsets.UTF_8);
        // app.log 重复出现同一条 ERROR 时应去重计数为 1
        Files.writeString(logDir.resolve("app.log"), String.join("\n",
                "2026-12-13 10:00:01.000|INFO |main|||c.b.m.MesApplication|Started MesApplication",
                errorLine,
                "2026-12-13 10:00:05.000|WARN |http-nio-8080-exec-2|trace-5|1003|c.b.m.c.XMemcachedClient|Memcached timeout key=12345"
        ) + "\n", StandardCharsets.UTF_8);

        Path outDir = tempDir.resolve("out");
        AnalysisResult result = new OpsLogAnalyzerService().analyze(logDir.toFile(), 200L, 10);
        List<File> csvFiles = new CsvReportWriter().writeAll(result, outDir.toFile());

        assertEquals(4, result.scannedFiles());
        assertEquals(4, result.totalHttpRequests());
        assertEquals(1, result.totalHttpErrors());
        assertEquals(2, result.slowRequests().size());
        assertEquals(1, result.rmiSummaries().size());
        assertEquals(2, result.errorTops().size());
        assertEquals(4, csvFiles.size());

        try (Reader reader = Files.newBufferedReader(outDir.resolve("api-perf-summary.csv"), StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build().parse(reader)) {
            List<CSVRecord> records = parser.getRecords();
            assertEquals(2, records.size());
            assertEquals("POST", records.get(0).get("method"));
            assertEquals("/api/wage/settlements/calculate", records.get(0).get("endpoint"));
            assertEquals("310", records.get(0).get("p95_ms"));
        }

        try (Reader reader = Files.newBufferedReader(outDir.resolve("error-top.csv"), StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build().parse(reader)) {
            List<CSVRecord> records = parser.getRecords();
            assertEquals(2, records.size());
            assertTrue(records.stream().allMatch(r -> "1".equals(r.get("occurrences"))));
        }
    }
}
