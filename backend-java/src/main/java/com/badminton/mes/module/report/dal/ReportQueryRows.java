package com.badminton.mes.module.report.dal;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 报表只读 SQL 的内部投影，避免把跨模块 Entity 暴露到 report API。
 *
 * @author 刘涵
 * @date 2026/07/13
 */
public final class ReportQueryRows {

    public record Aggregate(long planQuantity,
                            long inputQuantity,
                            long goodQuantity,
                            long defectQuantity,
                            long reworkQuantity,
                            long finishQuantity,
                            long occurrenceInputQuantity,
                            long reversalInputQuantity,
                            long occurrenceGoodQuantity,
                            long reversalGoodQuantity,
                            long occurrenceDefectQuantity,
                            long reversalDefectQuantity) {
    }

    public record ReportDetail(Long reportId,
                               String reportNo,
                               Long taskId,
                               String taskNo,
                               String workOrderNo,
                               Long productId,
                               String productName,
                               String batchNo,
                               Long workshopId,
                               String workshopName,
                               Long lineId,
                               String lineName,
                               Long processId,
                               String processName,
                               Integer recordType,
                               Long sourceReportId,
                               int inputQuantity,
                               int goodQuantity,
                               int defectQuantity,
                               int reworkQuantity,
                               String reverseReason,
                               LocalDateTime reportTime) {
    }

    public record RealtimeTask(Long taskId,
                               String taskNo,
                               String workOrderNo,
                               Long productId,
                               String productName,
                               String batchNo,
                               Long workshopId,
                               String workshopName,
                               Long lineId,
                               String lineName,
                               Integer planQuantity,
                               Integer inputQuantity,
                               Integer goodQuantity,
                               Integer defectQuantity,
                               Integer finishQuantity,
                               Integer taskStatus,
                               boolean abnormal,
                               LocalDateTime actualStartTime,
                               LocalDateTime updateTime) {
    }

    public record RealtimeSupport(long equipmentTotalCount,
                                  long runningEquipmentCount,
                                  long unavailableEquipmentCount,
                                  long openAndonCount,
                                  long criticalAndonCount) {
    }

    public record TraceTask(Long id,
                            String taskNo,
                            Long workOrderId,
                            String workOrderNo,
                            Long productId,
                            String productCode,
                            String productName,
                            String batchNo,
                            Long workshopId,
                            String workshopName,
                            Long lineId,
                            String lineName,
                            Integer planQuantity,
                            Integer inputQuantity,
                            Integer goodQuantity,
                            Integer defectQuantity,
                            Integer reworkQuantity,
                            Integer finishQuantity,
                            Integer taskStatus,
                            LocalDateTime actualStartTime,
                            LocalDateTime actualEndTime) {
    }

    public record TraceWorkOrder(Long id,
                                 String workOrderNo,
                                 String batchNo,
                                 Long productId,
                                 String productName,
                                 String spec,
                                 Integer planQuantity,
                                 Integer inputQuantity,
                                 Integer finishQuantity,
                                 Integer defectQuantity,
                                 Integer reworkQuantity,
                                 Integer orderStatus) {
    }

    public record TraceBarcode(Long id,
                               String barcodeValue,
                               Long barcodeTypeId,
                               Integer barcodeMode,
                               Long productId,
                               Long materialId,
                               String batchNo,
                               Integer barcodeStatus,
                               LocalDateTime createTime) {
    }

    public record TraceBarcodeUse(Long id,
                                  Long barcodeId,
                                  Long processId,
                                  Long userId,
                                  Long equipmentId,
                                  Integer useType,
                                  LocalDateTime businessTime) {
    }

    public record TraceProcessHistory(Long id,
                                      Long processId,
                                      String processCode,
                                      String processName,
                                      Integer actionType,
                                      Long operatorId,
                                      String actionReason,
                                      LocalDateTime operateTime) {
    }

    public record TraceMaterial(Long materialId,
                                String materialCode,
                                String materialName,
                                BigDecimal requireQuantity,
                                BigDecimal issuedQuantity) {
    }

    public record TraceOptionalSource(String sourceType,
                                      String sourceId,
                                      String summary,
                                      LocalDateTime eventTime) {
    }

    /**
     * 返修工单行。
     *
     * <p>用裸 SQL 查询而非复用 {@code SceneRepairWorkOrderRepository}，
     * 目的是让 report 模块不依赖 scene 模块的 JPA 实体——
     * 拆分 report-service 时若仍需扫描 scene 的实体，等于没拆。
     *
     * @param id 返修单主键
     * @param repairNo 返修单号
     * @param taskId 关联生产任务主键
     * @param batchNo 批次号
     * @param repairQuantity 返修数量
     * @param recheckResult 复检结果
     * @param recheckQuantity 复检数量
     * @param status 状态（库里以字符串存枚举名，如 PENDING/PASSED）
     * @param updatedTime 更新时间
     */
    public record SceneRepairRow(Long id,
                                 String repairNo,
                                 Long taskId,
                                 String batchNo,
                                 Integer repairQuantity,
                                 String recheckResult,
                                 Integer recheckQuantity,
                                 String status,
                                 LocalDateTime updatedTime) {
    }

    /**
     * 生产任务行的精简视图，仅含返修复检报表所需字段。
     *
     * <p>与 {@link TraceTask} 分开定义：追溯要的字段多（含工位、产线名称等），
     * 返修复检只需要「维度归属 + 基础标识」，
     * 混用一个宽 record 会让调用方拿到一堆 null 字段。
     *
     * @param id 任务主键
     * @param taskNo 任务编号
     * @param workOrderNo 工单号
     * @param productId 产品主键
     * @param productName 产品名称
     * @param workshopId 车间主键
     * @param lineId 产线主键
     */
    public record SceneTaskBrief(Long id,
                                 String taskNo,
                                 String workOrderNo,
                                 Long productId,
                                 String productName,
                                 Long workshopId,
                                 Long lineId) {
    }

    private ReportQueryRows() {
    }
}
