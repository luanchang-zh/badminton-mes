package com.badminton.mes.common.office;

import java.util.List;

/**
 * Apache POI 多格式导出数据模型集合。
 */
public final class OfficeExportModels {

    private OfficeExportModels() {
    }

    /** 生产订单进度行（用于 Excel 工作表 1）。 */
    public record WorkOrderProgressRow(
            String workOrderNo,
            String productName,
            String batchNo,
            long planQuantity,
            long finishQuantity,
            long defectQuantity,
            String statusLabel) {
    }

    /** 计件工资汇总行（用于 Excel 工作表 2）。 */
    public record WageSummaryRow(
            String settlementNo,
            String periodRange,
            long qualifiedQuantity,
            long defectQuantity,
            double totalAmountYuan,
            String statusLabel) {
    }

    /** 单项质检结果行（用于 Word 质检报告）。 */
    public record QualityItemRow(
            String itemCode,
            String itemName,
            String standardValue,
            String measuredValue,
            String judgmentResult,
            String defectDescription) {
    }

    /** 单批次质量检验报告数据（用于 Word 导出）。 */
    public record QualityReportData(
            String inspectionNo,
            String batchNo,
            String productName,
            int sampleQuantity,
            String conclusion,
            String disposition,
            String inspectedAt,
            List<QualityItemRow> items) {
    }

    /** 工序产量摘要行（用于 PPT 幻灯片表格）。 */
    public record ProcessSummaryRow(
            String processCode,
            String processName,
            long inputQuantity,
            long goodQuantity,
            long defectQuantity,
            String yieldRate) {
    }

    /** 生产日报/周报摘要数据（用于 PPT 导出）。 */
    public record ProductionBriefData(
            String title,
            String reportPeriod,
            String generatedAt,
            long planQuantity,
            long finishQuantity,
            String overallYieldRate,
            long onlineEquipmentCount,
            long openAndonCount,
            List<ProcessSummaryRow> processRows,
            List<String> highlights) {
    }
}
