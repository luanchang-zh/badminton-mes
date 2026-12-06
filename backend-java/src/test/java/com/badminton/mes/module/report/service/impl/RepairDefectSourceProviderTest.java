package com.badminton.mes.module.report.service.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.badminton.mes.module.report.dal.ReportQueryRows.SceneRepairRow;
import com.badminton.mes.module.report.dal.ReportQueryRows.SceneTaskBrief;
import com.badminton.mes.module.report.dal.SceneRepairQueryRepository;
import com.badminton.mes.module.report.service.dto.ReportQueryCriteria;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 返修复检不良来源的口径、范围过滤与数量上限测试。
 *
 * <p>测试对象已从 scene 模块的 JPA Repository 改为
 * {@link SceneRepairQueryRepository}（裸 SQL 投影），
 * 因此这里用 {@link SceneRepairRow} / {@link SceneTaskBrief} 造数据，
 * 不再构造 Entity——report 模块本来就不该依赖 Entity。
 *
 * @author 范家权
 */
class RepairDefectSourceProviderTest {

    @Test
    void continueRepairAndScrappedResultsContributeOccurrenceQuantity() {
        SceneRepairQueryRepository repairs = mock(SceneRepairQueryRepository.class);
        SceneRepairRow continueRepair = repair(1L, "CONTINUE_REPAIR", 4);
        SceneRepairRow scrapped = repair(2L, "SCRAPPED", 3);
        when(repairs.listAllActiveRepairs()).thenReturn(List.of(continueRepair, scrapped));
        when(repairs.findActiveTaskById(101L)).thenReturn(Optional.of(task()));

        var batch = new RepairDefectSourceProvider(repairs).load(criteria(), 10);

        assertThat(batch.records()).extracting("sourceType", "occurrenceQuantity")
                .containsExactly(tuple("REPAIR_RECHECK", 4L), tuple("REPAIR_RECHECK", 3L));
        assertThat(batch.records()).allSatisfy(record -> {
            assertThat(record.defectGroupNo()).startsWith("REPAIR:");
            assertThat(record.netQuantity()).isEqualTo(record.occurrenceQuantity());
        });
        assertThat(batch.warnings()).isEmpty();
    }

    @Test
    void passedRecheckIsRetainedWithZeroDefectOccurrence() {
        SceneRepairQueryRepository repairs = mock(SceneRepairQueryRepository.class);
        when(repairs.listAllActiveRepairs())
                .thenReturn(List.of(repair(1L, "PASSED", 5)));
        when(repairs.findActiveTaskById(101L)).thenReturn(Optional.of(task()));

        var record = new RepairDefectSourceProvider(repairs)
                .load(criteria(), 10).records().getFirst();

        assertThat(record.occurrenceQuantity()).isZero();
        assertThat(record.defectName()).isEqualTo("PASSED");
    }

    @Test
    void filtersMissingTasksOutOfScopeRowsAndHonorsLimit() {
        SceneRepairQueryRepository repairs = mock(SceneRepairQueryRepository.class);
        // 第一条任务不存在（历史脏数据），应被跳过；剩余两条受 limit=1 限制只取第一条。
        SceneRepairRow missingTask = repair(1L, "SCRAPPED", 1, 999L);
        SceneRepairRow first = repair(2L, "SCRAPPED", 2);
        SceneRepairRow second = repair(3L, "SCRAPPED", 3);
        when(repairs.listAllActiveRepairs()).thenReturn(List.of(missingTask, first, second));
        when(repairs.findActiveTaskById(999L)).thenReturn(Optional.empty());
        when(repairs.findActiveTaskById(101L)).thenReturn(Optional.of(task()));

        var records = new RepairDefectSourceProvider(repairs).load(criteria(), 1).records();

        assertThat(records).singleElement()
                .satisfies(record -> assertThat(record.sourceId()).isEqualTo(2L));
    }

    private static ReportQueryCriteria criteria() {
        return new ReportQueryCriteria(LocalDateTime.of(2026, 7, 17, 0, 0),
                LocalDateTime.of(2026, 7, 17, 23, 59), 10L, 20L, 30L,
                null, 101L, null, null, "BATCH-1", null);
    }

    private static SceneRepairRow repair(Long id, String result, int quantity) {
        return repair(id, result, quantity, 101L);
    }

    private static SceneRepairRow repair(Long id, String result, int quantity, Long taskId) {
        return new SceneRepairRow(id, "REPAIR-" + id, taskId, "BATCH-1", quantity,
                result, quantity, "PENDING", LocalDateTime.of(2026, 7, 17, 10, 0));
    }

    private static SceneTaskBrief task() {
        return new SceneTaskBrief(101L, "TASK-101", "WO-101", 30L, "羽毛球", 10L, 20L);
    }

    private static org.assertj.core.groups.Tuple tuple(Object... values) {
        return org.assertj.core.groups.Tuple.tuple(values);
    }
}
