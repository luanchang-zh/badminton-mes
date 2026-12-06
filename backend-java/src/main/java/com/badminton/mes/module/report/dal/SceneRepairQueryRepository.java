package com.badminton.mes.module.report.dal;

import java.util.List;
import java.util.Optional;

import com.badminton.mes.module.report.dal.ReportQueryRows.SceneRepairRow;
import com.badminton.mes.module.report.dal.ReportQueryRows.SceneTaskBrief;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 返修与生产任务的只读查询，供 report 模块使用。
 *
 * <p><b>为什么 report 不直接用 scene 模块的 JPA Repository：</b>
 * {@code report-service} 要拆成独立进程，启动时只扫
 * {@code com.badminton.mes.common} 与 {@code com.badminton.mes.module.report}。
 * 一旦 report 的代码引用了 scene 的 JPA 实体/Repository，
 * 就必须把整个 scene 模块也扫进来，拆分就失去意义（等于把单体复制一份）。
 *
 * <p>因此这里用与 report 模块既有风格一致的裸 SQL：
 * {@link NamedParameterJdbcTemplate} + 不可变 record 投影，
 * 只读需要的列，不暴露任何 Entity。
 *
 * <p>本类只发 SELECT，无写操作。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@Repository
public class SceneRepairQueryRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    /**
     * 构造查询仓库。
     *
     * @param jdbcTemplate 命名参数 JDBC 模板
     */
    public SceneRepairQueryRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 查询全部未删除的返修工单，按创建时间升序。
     *
     * <p>保留「全量取回后由调用方按时间与维度过滤」的原有语义：
     * 返修单量级小（单车间日均个位数），在 SQL 里加复杂条件反而
     * 会让报表口径与原有实现产生偏差。若要优化，应先把过滤条件下推到 SQL。
     *
     * @return 返修工单行列表
     */
    public List<SceneRepairRow> listAllActiveRepairs() {
        String sql = """
                SELECT id,
                       repair_no,
                       task_id,
                       batch_no,
                       repair_quantity,
                       recheck_result,
                       recheck_quantity,
                       status,
                       updated_time
                FROM scene_repair_work_order
                WHERE is_deleted = 0
                ORDER BY created_time ASC
                """;
        return jdbcTemplate.query(sql, (rs, rowNumber) -> new SceneRepairRow(
                rs.getLong("id"),
                rs.getString("repair_no"),
                // task_id 允许为空，用 getObject 避免 null 被读成 0。
                rs.getObject("task_id", Long.class),
                rs.getString("batch_no"),
                rs.getObject("repair_quantity", Integer.class),
                rs.getString("recheck_result"),
                rs.getObject("recheck_quantity", Integer.class),
                rs.getString("status"),
                rs.getObject("updated_time", java.time.LocalDateTime.class)));
    }

    /**
     * 按批次号查询未删除的返修工单，按创建时间升序。
     *
     * @param batchNo 批次号
     * @return 返修工单行列表
     */
    public List<SceneRepairRow> listActiveRepairsByBatchNo(String batchNo) {
        String sql = """
                SELECT id,
                       repair_no,
                       task_id,
                       batch_no,
                       repair_quantity,
                       recheck_result,
                       recheck_quantity,
                       status,
                       updated_time
                FROM scene_repair_work_order
                WHERE is_deleted = 0
                  AND batch_no = :batchNo
                ORDER BY created_time ASC
                """;
        return jdbcTemplate.query(sql, new MapSqlParameterSource("batchNo", batchNo),
                (rs, rowNumber) -> new SceneRepairRow(
                        rs.getLong("id"),
                        rs.getString("repair_no"),
                        rs.getObject("task_id", Long.class),
                        rs.getString("batch_no"),
                        rs.getObject("repair_quantity", Integer.class),
                        rs.getString("recheck_result"),
                        rs.getObject("recheck_quantity", Integer.class),
                        rs.getString("status"),
                        rs.getObject("updated_time", java.time.LocalDateTime.class)));
    }

    /**
     * 按主键查询未删除的生产任务。
     *
     * @param taskId 任务主键
     * @return 任务精简视图；不存在或已删除时为空
     */
    public Optional<SceneTaskBrief> findActiveTaskById(Long taskId) {
        String sql = """
                SELECT id, task_no, work_order_no, product_id, product_name, workshop_id, line_id
                FROM prod_task
                WHERE id = :taskId
                  AND is_deleted = 0
                """;
        List<SceneTaskBrief> rows = jdbcTemplate.query(sql,
                new MapSqlParameterSource("taskId", taskId),
                (rs, rowNumber) -> new SceneTaskBrief(
                        rs.getLong("id"),
                        rs.getString("task_no"),
                        rs.getString("work_order_no"),
                        rs.getObject("product_id", Long.class),
                        rs.getString("product_name"),
                        rs.getObject("workshop_id", Long.class),
                        rs.getObject("line_id", Long.class)));
        return rows.stream().findFirst();
    }
}
