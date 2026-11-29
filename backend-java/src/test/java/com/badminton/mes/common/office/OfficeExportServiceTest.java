package com.badminton.mes.common.office;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.util.List;

import com.badminton.mes.common.office.OfficeExportModels.ProcessSummaryRow;
import com.badminton.mes.common.office.OfficeExportModels.ProductionBriefData;
import com.badminton.mes.common.office.OfficeExportModels.QualityItemRow;
import com.badminton.mes.common.office.OfficeExportModels.QualityReportData;
import com.badminton.mes.common.office.OfficeExportModels.WageSummaryRow;
import com.badminton.mes.common.office.OfficeExportModels.WorkOrderProgressRow;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OfficeExportServiceTest {

    private final OfficeExportService exportService = new OfficeExportService();

    @Test
    @DisplayName("Apache POI 导出 Excel 包含双工作表、合并标题与 SUM 公式")
    void exportExcelProducesValidWorkbookWithFormulas() throws Exception {
        byte[] bytes = exportService.exportProductionAndWageExcel(
                List.of(
                        new WorkOrderProgressRow("WO-001", "比赛级羽毛球", "B202611", 1000, 850, 12, "生产中"),
                        new WorkOrderProgressRow("WO-002", "训练级羽毛球", "B202612", 500, 500, 5, "已完工")
                ),
                List.of(
                        new WageSummaryRow("WS-001", "2026-11-01 ~ 2026-11-15", 850, 12, 1250.50, "已审核")
                )
        );
        assertThat(bytes).isNotEmpty();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(2);
            var orderSheet = wb.getSheetAt(0);
            assertThat(orderSheet.getSheetName()).isEqualTo("生产订单进度");
            assertThat(orderSheet.getNumMergedRegions()).isGreaterThanOrEqualTo(1);
            var totalRow = orderSheet.getRow(4);
            assertThat(totalRow.getCell(3).getCellType()).isEqualTo(CellType.FORMULA);
            assertThat(totalRow.getCell(3).getCellFormula()).isEqualTo("SUM(D3:D4)");

            var wageSheet = wb.getSheetAt(1);
            assertThat(wageSheet.getSheetName()).isEqualTo("计件工资汇总");
            assertThat(wageSheet.getRow(3).getCell(4).getCellFormula()).isEqualTo("SUM(E3:E3)");
        }
    }

    @Test
    @DisplayName("Apache POI 导出 Word 生成质检元信息表与明细表")
    void exportWordProducesValidDocx() throws Exception {
        byte[] bytes = exportService.exportQualityInspectionWord(new QualityReportData(
                "QC-20261129-01",
                "B202611",
                "比赛级羽毛球",
                50,
                "PASS",
                "准予放行入库",
                "2026-11-29 17:00:00",
                List.of(new QualityItemRow("QI-01", "耐打度测试", ">= 180 次", "196 次", "PASS", ""))
        ));
        assertThat(bytes).isNotEmpty();

        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            assertThat(doc.getParagraphs()).isNotEmpty();
            assertThat(doc.getTables()).hasSize(2);
            assertThat(doc.getTables().get(1).getNumberOfRows()).isEqualTo(2);
        }
    }

    @Test
    @DisplayName("Apache POI 导出 PPT 生成 4 页结构化生产简报")
    void exportPptProducesFourSlides() throws Exception {
        byte[] bytes = exportService.exportProductionBriefPpt(new ProductionBriefData(
                "羽毛球 MES 运行简报",
                "2026-11-29",
                "2026-11-29 17:30:00",
                1500,
                1350,
                "98.5%",
                12,
                1,
                List.of(new ProcessSummaryRow("P-01", "植毛", 1400, 1380, 20, "98.6%")),
                List.of("1. 运行正常")
        ));
        assertThat(bytes).isNotEmpty();

        try (XMLSlideShow ppt = new XMLSlideShow(new ByteArrayInputStream(bytes))) {
            assertThat(ppt.getSlides()).hasSize(4);
        }
    }
}
