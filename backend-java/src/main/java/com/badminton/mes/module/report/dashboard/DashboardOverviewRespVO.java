package com.badminton.mes.module.report.dashboard;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

/**
 * 实时数据大屏综合概览响应对象。
 */
@Data
public class DashboardOverviewRespVO {

    private LocalDateTime snapshotTime;
    private long version;
    private String dataStatus;
    private KpiSummary kpiSummary = new KpiSummary();
    private List<ProcessOutputItem> processOutputs = List.of();
    private List<HourlyTrendItem> hourlyTrends = List.of();
    private List<DefectReasonItem> defectReasons = List.of();
    private EquipmentOeeMetric equipmentOee = new EquipmentOeeMetric();
    private List<RegionalFlowItem> regionalFlows = List.of();

    @Data
    public static class KpiSummary {
        private long planQuantity;
        private long finishQuantity;
        private long goodQuantity;
        private long defectQuantity;
        private BigDecimal yieldRate = BigDecimal.ZERO;
        private long equipmentTotalCount;
        private long onlineEquipmentCount;
        private long openAndonCount;
        private long criticalAndonCount;
    }

    @Data
    public static class ProcessOutputItem {
        private String processCode;
        private String processName;
        private long inputQuantity;
        private long goodQuantity;
        private long defectQuantity;
    }

    @Data
    public static class HourlyTrendItem {
        private String hourLabel;
        private long outputQuantity;
        private long goodQuantity;
        private long defectQuantity;
        private BigDecimal yieldRate = BigDecimal.ZERO;
    }

    @Data
    public static class DefectReasonItem {
        private String defectCode;
        private String defectName;
        private long quantity;
        private BigDecimal ratio = BigDecimal.ZERO;
    }

    @Data
    public static class EquipmentOeeMetric {
        private BigDecimal utilizationRate = BigDecimal.ZERO;
        private long totalCount;
        private long runningCount;
        private long unavailableCount;
        private long idleCount;
    }

    @Data
    public static class RegionalFlowItem {
        private String regionName;
        private String workshopName;
        private double longitude;
        private double latitude;
        private long orderCount;
        private long planQuantity;
        private long finishQuantity;
        private BigDecimal yieldRate = BigDecimal.ZERO;
    }
}
