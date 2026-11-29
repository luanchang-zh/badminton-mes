package com.badminton.mes.module.report.dashboard;

/**
 * 实时数据大屏聚合快照与多格式导出准备服务。
 */
public interface DashboardSnapshotService {

    /** 获取当前大屏快照（有缓存则返回，否则刷新）。 */
    DashboardOverviewRespVO getOverview();

    /** 强制刷新大屏快照并递增版本号。 */
    DashboardOverviewRespVO refreshOverview();

    /** 判断手动刷新是否满足令牌桶限流许可。 */
    boolean tryAcquireManualRefresh();

    /** 导出「生产订单进度 + 计件工资汇总」Excel。 */
    byte[] exportExcelReport();

    /** 导出单批次质量检验 Word 报告。 */
    byte[] exportWordReport(String batchNo);

    /** 导出生产日报/周报 PPT 摘要。 */
    byte[] exportPptReport();
}
