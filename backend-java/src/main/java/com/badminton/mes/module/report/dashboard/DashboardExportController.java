package com.badminton.mes.module.report.dashboard;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Apache POI 多格式报表导出控制器（Excel / Word / PPT）。
 */
@RestController
@RequestMapping("/api/report/dashboard/export")
public class DashboardExportController {

    private static final Logger perfLog = LoggerFactory.getLogger("com.badminton.mes.perf");
    private static final MediaType XLSX_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final MediaType DOCX_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    private static final MediaType PPTX_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.presentationml.presentation");

    private final DashboardSnapshotService snapshotService;

    public DashboardExportController(DashboardSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    /** 导出生产订单进度与计件工资汇总 Excel (.xlsx)。 */
    @GetMapping("/excel")
    public ResponseEntity<byte[]> exportExcel() {
        long startNanos = System.nanoTime();
        byte[] bytes = snapshotService.exportExcelReport();
        perfLog.info("POI_EXPORT|XLSX|bytes={}|{}ms", bytes.length, (System.nanoTime() - startNanos) / 1_000_000L);
        return buildFileResponse(bytes, "羽毛球MES生产与工资汇总-" + LocalDate.now() + ".xlsx", XLSX_TYPE);
    }

    /** 导出单批次质量检验报告 Word (.docx)。 */
    @GetMapping("/word")
    public ResponseEntity<byte[]> exportWord(@RequestParam(required = false) String batchNo) {
        long startNanos = System.nanoTime();
        byte[] bytes = snapshotService.exportWordReport(batchNo);
        perfLog.info("POI_EXPORT|DOCX|bytes={}|{}ms", bytes.length, (System.nanoTime() - startNanos) / 1_000_000L);
        return buildFileResponse(bytes, "羽毛球MES质量检验报告-" + LocalDate.now() + ".docx", DOCX_TYPE);
    }

    /** 导出生产日报/周报摘要幻灯片 PPT (.pptx)。 */
    @GetMapping("/ppt")
    public ResponseEntity<byte[]> exportPpt() {
        long startNanos = System.nanoTime();
        byte[] bytes = snapshotService.exportPptReport();
        perfLog.info("POI_EXPORT|PPTX|bytes={}|{}ms", bytes.length, (System.nanoTime() - startNanos) / 1_000_000L);
        return buildFileResponse(bytes, "羽毛球MES生产运行简报-" + LocalDate.now() + ".pptx", PPTX_TYPE);
    }

    private ResponseEntity<byte[]> buildFileResponse(byte[] bytes, String filename, MediaType mediaType) {
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.setContentDisposition(ContentDisposition.attachment().filename(encoded, StandardCharsets.UTF_8).build());
        headers.setContentLength(bytes.length);
        return ResponseEntity.ok().headers(headers).body(bytes);
    }
}
