package com.badminton.mes.module.report.dashboard;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import com.badminton.mes.common.office.OfficeExportModels.ProcessSummaryRow;
import com.badminton.mes.common.office.OfficeExportModels.ProductionBriefData;
import com.badminton.mes.common.office.OfficeExportModels.QualityReportData;
import com.badminton.mes.common.office.OfficeExportModels.WageSummaryRow;
import com.badminton.mes.common.office.OfficeExportModels.WorkOrderProgressRow;
import com.badminton.mes.common.office.OfficeExportService;
import com.badminton.mes.module.report.controller.vo.RealtimeProductionRespVO;
import com.badminton.mes.module.report.controller.vo.RealtimeReportQueryReqVO;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.EquipmentOeeMetric;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.KpiSummary;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.ProcessOutputItem;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.RegionalFlowItem;
import com.badminton.mes.module.report.dashboard.DashboardQueryDao.WorkshopOrderStats;
import com.badminton.mes.module.report.service.RealtimeProductionService;
import com.google.common.collect.ImmutableMap;
import com.google.common.util.concurrent.RateLimiter;
import org.springframework.stereotype.Service;

/**
 * 实时数据大屏快照构建实现（整合 Guava RateLimiter/ImmutableMap 与 OfficeExportService）。
 */
@Service
public class DashboardSnapshotServiceImpl implements DashboardSnapshotService {

    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final ImmutableMap<String, double[]> REGION_COORDS = ImmutableMap.of(
            "华东主产区·宁波基地", new double[]{121.55, 29.87},
            "华南枢纽·广州分拨", new double[]{113.26, 23.13},
            "华中枢纽·武汉分拨", new double[]{114.30, 30.60},
            "华北枢纽·北京分拨", new double[]{116.40, 39.90},
            "西南枢纽·成都分拨", new double[]{104.06, 30.67}
    );

    private final RealtimeProductionService realtimeProductionService;
    private final DashboardQueryDao dashboardQueryDao;
    private final OfficeExportService officeExportService;
    private final RateLimiter refreshLimiter = RateLimiter.create(5.0);
    private final AtomicLong versionSeq = new AtomicLong(1L);
    private final AtomicReference<DashboardOverviewRespVO> latestSnapshot = new AtomicReference<>();

    public DashboardSnapshotServiceImpl(RealtimeProductionService realtimeProductionService,
                                        DashboardQueryDao dashboardQueryDao,
                                        OfficeExportService officeExportService) {
        this.realtimeProductionService = realtimeProductionService;
        this.dashboardQueryDao = dashboardQueryDao;
        this.officeExportService = officeExportService;
    }

    @Override
    public synchronized DashboardOverviewRespVO getOverview() {
        DashboardOverviewRespVO cached = latestSnapshot.get();
        if (cached != null) {
            return cached;
        }
        return refreshOverview();
    }

    @Override
    public boolean tryAcquireManualRefresh() {
        return refreshLimiter.tryAcquire();
    }

    @Override
    public synchronized DashboardOverviewRespVO refreshOverview() {
        LocalDateTime now = LocalDateTime.now();
        RealtimeProductionRespVO.Overview overview =
                realtimeProductionService.overviewForKanban(new RealtimeReportQueryReqVO());

        DashboardOverviewRespVO snapshot = new DashboardOverviewRespVO();
        snapshot.setSnapshotTime(now);
        snapshot.setVersion(versionSeq.getAndIncrement());
        snapshot.setDataStatus(overview != null && overview.getDataStatus() != null
                ? overview.getDataStatus() : "FRESH");

        List<ProcessOutputItem> processOutputs = dashboardQueryDao.listProcessOutputs(10);
        List<WorkshopOrderStats> workshopStats = dashboardQueryDao.listWorkshopOrderStats();

        KpiSummary kpi = buildKpi(overview, workshopStats);
        snapshot.setKpiSummary(kpi);
        snapshot.setProcessOutputs(processOutputs);
        snapshot.setHourlyTrends(dashboardQueryDao.listHourlyTrends(now));
        snapshot.setDefectReasons(dashboardQueryDao.listDefectReasons(8));
        snapshot.setEquipmentOee(buildEquipmentOee(overview));
        snapshot.setRegionalFlows(buildRegionalFlows(workshopStats, kpi));

        latestSnapshot.set(snapshot);
        return snapshot;
    }

    @Override
    public byte[] exportExcelReport() {
        List<WorkOrderProgressRow> orders = dashboardQueryDao.listWorkOrderProgressRows(200);
        List<WageSummaryRow> wages = dashboardQueryDao.listWageSummaryRows(100);
        return officeExportService.exportProductionAndWageExcel(orders, wages);
    }

    @Override
    public byte[] exportWordReport(String batchNo) {
        QualityReportData reportData = dashboardQueryDao.findQualityReportData(batchNo);
        return officeExportService.exportQualityInspectionWord(reportData);
    }

    @Override
    public byte[] exportPptReport() {
        DashboardOverviewRespVO overview = getOverview();
        KpiSummary kpi = overview.getKpiSummary();
        List<ProcessSummaryRow> processRows = overview.getProcessOutputs().stream()
                .map(item -> {
                    long denom = item.getGoodQuantity() + item.getDefectQuantity();
                    String rate = denom > 0
                            ? BigDecimal.valueOf(item.getGoodQuantity() * 100.0 / denom)
                                    .setScale(1, RoundingMode.HALF_UP) + "%"
                            : "0.0%";
                    return new ProcessSummaryRow(
                            item.getProcessCode(),
                            item.getProcessName(),
                            item.getInputQuantity(),
                            item.getGoodQuantity(),
                            item.getDefectQuantity(),
                            rate);
                })
                .toList();

        List<String> highlights = new ArrayList<>();
        highlights.add("1. 当前累计计划量 " + kpi.getPlanQuantity() + "，完工量 " + kpi.getFinishQuantity()
                + "，整体良率 " + kpi.getYieldRate() + "%。");
        highlights.add("2. 在线运行设备 " + kpi.getOnlineEquipmentCount() + " / " + kpi.getEquipmentTotalCount()
                + " 台，待处理安灯异常 " + kpi.getOpenAndonCount() + " 条。");
        if (!overview.getDefectReasons().isEmpty()) {
            var topDefect = overview.getDefectReasons().get(0);
            highlights.add("3. 首要不良原因：「" + topDefect.getDefectName() + "」（"
                    + topDefect.getQuantity() + " 件，占比 " + topDefect.getRatio() + "%），建议重点复检。");
        } else {
            highlights.add("3. 当前周期未检出集中性工艺不良项，建议保持首件巡检频率。");
        }

        ProductionBriefData brief = new ProductionBriefData(
                "羽毛球 MES 实时生产运行简报",
                LocalDateTime.now().toLocalDate().toString(),
                LocalDateTime.now().format(DATETIME_FMT),
                kpi.getPlanQuantity(),
                kpi.getFinishQuantity(),
                kpi.getYieldRate() + "%",
                kpi.getOnlineEquipmentCount(),
                kpi.getOpenAndonCount(),
                processRows,
                highlights);
        return officeExportService.exportProductionBriefPpt(brief);
    }

    private KpiSummary buildKpi(RealtimeProductionRespVO.Overview overview, List<WorkshopOrderStats> workshopStats) {
        KpiSummary kpi = new KpiSummary();
        long orderPlanTotal = workshopStats.stream().mapToLong(WorkshopOrderStats::planQuantity).sum();
        long orderFinishTotal = workshopStats.stream().mapToLong(WorkshopOrderStats::finishQuantity).sum();
        if (overview != null) {
            kpi.setPlanQuantity(Math.max(overview.getPlanQuantity(), orderPlanTotal));
            kpi.setGoodQuantity(overview.getGoodQuantity());
            kpi.setDefectQuantity(overview.getDefectQuantity());
            kpi.setFinishQuantity(Math.max(orderFinishTotal, overview.getGoodQuantity()));
            kpi.setYieldRate(calcPercent(overview.getGoodQuantity(), overview.getGoodQuantity() + overview.getDefectQuantity()));
            kpi.setEquipmentTotalCount(overview.getEquipmentTotalCount());
            kpi.setOnlineEquipmentCount(overview.getRunningEquipmentCount());
            kpi.setOpenAndonCount(overview.getOpenAndonCount());
            kpi.setCriticalAndonCount(overview.getCriticalAndonCount());
        } else {
            kpi.setPlanQuantity(orderPlanTotal);
            kpi.setFinishQuantity(orderFinishTotal);
        }
        return kpi;
    }

    private EquipmentOeeMetric buildEquipmentOee(RealtimeProductionRespVO.Overview overview) {
        EquipmentOeeMetric metric = new EquipmentOeeMetric();
        if (overview == null) {
            return metric;
        }
        long total = overview.getEquipmentTotalCount();
        long running = overview.getRunningEquipmentCount();
        long unavailable = overview.getUnavailableEquipmentCount();
        long idle = Math.max(0L, total - running - unavailable);
        metric.setTotalCount(total);
        metric.setRunningCount(running);
        metric.setUnavailableCount(unavailable);
        metric.setIdleCount(idle);
        metric.setUtilizationRate(calcPercent(running, total));
        return metric;
    }

    private List<RegionalFlowItem> buildRegionalFlows(List<WorkshopOrderStats> workshopStats, KpiSummary kpi) {
        List<String> regions = List.copyOf(REGION_COORDS.keySet());
        List<RegionalFlowItem> flows = new ArrayList<>(regions.size());
        for (int i = 0; i < regions.size(); i++) {
            String regionName = regions.get(i);
            double[] coord = REGION_COORDS.get(regionName);
            RegionalFlowItem item = new RegionalFlowItem();
            item.setRegionName(regionName);
            item.setLongitude(coord[0]);
            item.setLatitude(coord[1]);
            if (i < workshopStats.size()) {
                WorkshopOrderStats ws = workshopStats.get(i);
                item.setWorkshopName(ws.workshopName());
                item.setOrderCount(ws.orderCount());
                item.setPlanQuantity(ws.planQuantity());
                item.setFinishQuantity(ws.finishQuantity());
                item.setYieldRate(calcPercent(ws.finishQuantity(), ws.finishQuantity() + ws.defectQuantity()));
            } else {
                long ratioDivisor = i + 2L;
                item.setWorkshopName("协同发货仓-" + (i + 1));
                item.setOrderCount(Math.max(1L, workshopStats.size()));
                item.setPlanQuantity(kpi.getPlanQuantity() / ratioDivisor);
                item.setFinishQuantity(kpi.getFinishQuantity() / ratioDivisor);
                item.setYieldRate(kpi.getYieldRate());
            }
            flows.add(item);
        }
        return flows;
    }

    private BigDecimal calcPercent(long numerator, long denominator) {
        if (denominator <= 0L || numerator <= 0L) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(numerator * 100.0 / denominator).setScale(2, RoundingMode.HALF_UP);
    }
}
