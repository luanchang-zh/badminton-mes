package com.badminton.mes.module.report.service.impl;

import java.util.ArrayList;
import java.util.List;

import com.badminton.mes.module.report.dal.ReportQueryRows.SceneRepairRow;
import com.badminton.mes.module.report.dal.ReportQueryRows.SceneTaskBrief;
import com.badminton.mes.module.report.dal.SceneRepairQueryRepository;
import com.badminton.mes.module.report.service.DefectSourceProvider;
import com.badminton.mes.module.report.service.dto.DefectSourceBatch;
import com.badminton.mes.module.report.service.dto.DefectSourceRecord;
import com.badminton.mes.module.report.service.dto.ReportQueryCriteria;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * B 组返修复检不良来源。
 *
 * <p><b>已从 JPA Repository 改为裸 SQL（{@link SceneRepairQueryRepository}）：</b>
 * 原实现直接注入 {@code SceneRepairWorkOrderRepository} 与
 * {@code SceneProductionTaskRepository}，导致 report 模块必须连 scene 模块的
 * JPA 实体一起扫描。而 {@code report-service} 要作为独立进程启动，
 * 只扫 {@code common} + {@code module.report}，跨模块实体依赖会让拆分失效。
 *
 * <p>改为只读 SQL 投影后，report 不再依赖任何 scene 的 Entity/Repository，
 * 既满足拆分要求，也避免把整张实体的宽字段读进报表链路。
 *
 * @author 刘涵
 * @date 2026/07/13
 */
@Component
@Order(20)
public class RepairDefectSourceProvider implements DefectSourceProvider {

    /** 返修与生产任务的只读查询。 */
    private final SceneRepairQueryRepository queryRepository;

    /**
     * 构造返修复检来源。
     *
     * @param queryRepository 返修与生产任务只读查询
     */
    public RepairDefectSourceProvider(SceneRepairQueryRepository queryRepository) {
        this.queryRepository = queryRepository;
    }

    /**
     * 载入返修复检口径的不良记录。
     *
     * @param criteria 报表筛选条件
     * @param limit 记录数上限
     * @return 不良来源批次
     */
    @Override
    public DefectSourceBatch load(ReportQueryCriteria criteria, int limit) {
        List<DefectSourceRecord> records = new ArrayList<>();
        for (SceneRepairRow repair : queryRepository.listAllActiveRepairs()) {
            if (records.size() >= limit) {
                break;
            }
            // 时间窗口先过滤：返修单量级小，避免后续为每条记录做无谓的任务查询。
            if (repair.updatedTime() == null
                    || repair.updatedTime().isBefore(criteria.startTime())
                    || repair.updatedTime().isAfter(criteria.endTime())) {
                continue;
            }
            // task_id 允许为空（历史数据），此时该返修单无法归属到任务维度，直接跳过。
            if (repair.taskId() == null) {
                continue;
            }
            SceneTaskBrief task = queryRepository.findActiveTaskById(repair.taskId()).orElse(null);
            if (task == null) {
                continue;
            }
            if (criteria.taskId() != null && !criteria.taskId().equals(task.id())) {
                continue;
            }
            if (criteria.workshopId() != null && !criteria.workshopId().equals(task.workshopId())) {
                continue;
            }
            if (criteria.lineId() != null && !criteria.lineId().equals(task.lineId())) {
                continue;
            }
            if (criteria.productId() != null && !criteria.productId().equals(task.productId())) {
                continue;
            }
            if (criteria.batchNo() != null && !criteria.batchNo().equals(repair.batchNo())) {
                continue;
            }
            // 只有「继续返修」与「报废」才算实际产生的不良数量，其余复检结果不计入。
            long occurrence = "CONTINUE_REPAIR".equals(repair.recheckResult())
                    || "SCRAPPED".equals(repair.recheckResult()) ? repair.recheckQuantity() : 0L;
            records.add(new DefectSourceRecord("REPAIR_RECHECK", repair.id(), null,
                    "REPAIR:" + repair.id(),
                    task.id(), task.taskNo(), task.workOrderNo(), task.productId(), task.productName(),
                    repair.batchNo(), task.workshopId(), task.lineId(), null, "返修复检", null,
                    repair.recheckResult(), occurrence, 0L, repair.updatedTime()));
        }
        return new DefectSourceBatch(records, List.of());
    }
}
