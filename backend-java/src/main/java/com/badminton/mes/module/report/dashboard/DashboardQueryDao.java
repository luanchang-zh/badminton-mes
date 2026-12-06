package com.badminton.mes.module.report.dashboard;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badminton.mes.common.office.OfficeExportModels.QualityItemRow;
import com.badminton.mes.common.office.OfficeExportModels.QualityReportData;
import com.badminton.mes.common.office.OfficeExportModels.WageSummaryRow;
import com.badminton.mes.common.office.OfficeExportModels.WorkOrderProgressRow;
import com.badminton.mes.common.datasource.ReadOnlyRoute;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.DefectReasonItem;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.HourlyTrendItem;
import com.badminton.mes.module.report.dashboard.DashboardOverviewRespVO.ProcessOutputItem;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 实时数据大屏与 POI 导出专用的只读聚合 DAO（兼容 MySQL 8.4 与 H2）。
 *
 * <p><b>为什么这里标注 {@link ReadOnlyRoute}：</b>
 * 本 DAO 直接用 {@link NamedParameterJdbcTemplate} 发聚合 SQL，**不开事务**。
 * 项目里其他查询走 {@code @Transactional(readOnly = true)}，
 * {@code ReadWriteRoutingDataSource} 能从事务只读标志自动路由到从库；
 * 但这里没有事务上下文可读，若不显式标注，所有大屏查询都会落到主库。
 *
 * <p>大屏是典型的「读多写少 + 高频轮询」负载：前端每隔几秒拉一次聚合结果，
 * 而这些 SQL 往往要扫大范围数据。让它们走从库，可以避免与报工、派工等
 * 写操作争抢主库连接池和 IO。
 *
 * <p>安全性：本类所有方法均为 SELECT，无任何写操作，路由到只读从库不会出错。
 */
@Repository
@ReadOnlyRoute
public class DashboardQueryDao {

    private static final Logger log = LoggerFactory.getLogger(DashboardQueryDao.class);
    private static final DateTimeFormatter HOUR_FMT = DateTimeFormatter.ofPattern("HH:00");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public DashboardQueryDao(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 查询各工序净产量汇总（正常报工减冲销）。 */
    public List<ProcessOutputItem> listProcessOutputs(int limit) {
        String sql = """
                SELECT COALESCE(p.process_code, CONCAT('P-', r.process_id)) AS process_code,
                       COALESCE(p.process_name, CONCAT('工序#', r.process_id)) AS process_name,
                       COALESCE(SUM(CASE WHEN r.record_type = 1 THEN r.input_quantity ELSE -r.input_quantity END), 0) AS input_qty,
                       COALESCE(SUM(CASE WHEN r.record_type = 1 THEN r.good_quantity ELSE -r.good_quantity END), 0) AS good_qty,
                       COALESCE(SUM(CASE WHEN r.record_type = 1 THEN r.defect_quantity ELSE -r.defect_quantity END), 0) AS defect_qty
                FROM prod_report r
                LEFT JOIN craft_process p ON p.id = r.process_id AND p.is_deleted = 0
                WHERE r.is_deleted = 0
                GROUP BY r.process_id, p.process_code, p.process_name
                ORDER BY good_qty DESC, input_qty DESC
                LIMIT :limit
                """;
        try {
            return jdbcTemplate.query(sql, new MapSqlParameterSource("limit", limit), (rs, rowNum) -> {
                ProcessOutputItem item = new ProcessOutputItem();
                item.setProcessCode(rs.getString("process_code"));
                item.setProcessName(rs.getString("process_name"));
                item.setInputQuantity(Math.max(0L, rs.getLong("input_qty")));
                item.setGoodQuantity(Math.max(0L, rs.getLong("good_qty")));
                item.setDefectQuantity(Math.max(0L, rs.getLong("defect_qty")));
                return item;
            });
        } catch (DataAccessException ex) {
            log.warn("大屏工序产量查询降级为空列表: {}", ex.getMessage());
            return List.of();
        }
    }

    /** 查询近 24 小时每小时产出与良率趋势（在 Java 层按小时分桶以兼容 MySQL 与 H2）。 */
    public List<HourlyTrendItem> listHourlyTrends(LocalDateTime now) {
        LocalDateTime endHour = now.withMinute(0).withSecond(0).withNano(0);
        LocalDateTime startHour = endHour.minusHours(23);
        Map<String, long[]> buckets = new LinkedHashMap<>();
        for (int i = 0; i < 24; i++) {
            buckets.put(startHour.plusHours(i).format(HOUR_FMT), new long[]{0L, 0L, 0L});
        }

        String sql = """
                SELECT r.report_time, r.record_type, r.input_quantity, r.good_quantity, r.defect_quantity
                FROM prod_report r
                WHERE r.is_deleted = 0
                  AND r.report_time >= :since
                ORDER BY r.report_time ASC
                """;
        try {
            jdbcTemplate.query(sql, new MapSqlParameterSource("since", startHour), rs -> {
                LocalDateTime reportTime = rs.getObject("report_time", LocalDateTime.class);
                if (reportTime == null) {
                    return;
                }
                String key = reportTime.format(HOUR_FMT);
                long[] acc = buckets.get(key);
                if (acc == null) {
                    return;
                }
                int sign = rs.getInt("record_type") == 2 ? -1 : 1;
                acc[0] += sign * rs.getLong("input_quantity");
                acc[1] += sign * rs.getLong("good_quantity");
                acc[2] += sign * rs.getLong("defect_quantity");
            });
        } catch (DataAccessException ex) {
            log.warn("大屏 24 小时趋势查询降级为零基线: {}", ex.getMessage());
        }

        List<HourlyTrendItem> items = new ArrayList<>(24);
        for (Map.Entry<String, long[]> entry : buckets.entrySet()) {
            long[] v = entry.getValue();
            long good = Math.max(0L, v[1]);
            long defect = Math.max(0L, v[2]);
            long output = Math.max(good + defect, Math.max(0L, v[0]));
            HourlyTrendItem item = new HourlyTrendItem();
            item.setHourLabel(entry.getKey());
            item.setOutputQuantity(output);
            item.setGoodQuantity(good);
            item.setDefectQuantity(defect);
            item.setYieldRate(calcRate(good, good + defect));
            items.add(item);
        }
        return items;
    }

    /** 查询不良品原因占比（合并原因主档，无关联名称时回退原因编码）。 */
    public List<DefectReasonItem> listDefectReasons(int limit) {
        String sql = """
                SELECT COALESCE(dr.reason_code, CONCAT('R-', d.defect_reason_id)) AS defect_code,
                       COALESCE(dr.reason_name, CONCAT('不良原因#', d.defect_reason_id)) AS defect_name,
                       COALESCE(SUM(d.defect_quantity), 0) AS qty
                FROM prod_report_defect d
                LEFT JOIN craft_process_defect_reason dr ON dr.id = d.defect_reason_id AND dr.is_deleted = 0
                WHERE d.is_deleted = 0
                GROUP BY d.defect_reason_id, dr.reason_code, dr.reason_name
                ORDER BY qty DESC
                LIMIT :limit
                """;
        try {
            List<DefectReasonItem> rows = jdbcTemplate.query(sql, new MapSqlParameterSource("limit", limit), (rs, rowNum) -> {
                DefectReasonItem item = new DefectReasonItem();
                item.setDefectCode(rs.getString("defect_code"));
                item.setDefectName(rs.getString("defect_name"));
                item.setQuantity(Math.max(0L, rs.getLong("qty")));
                return item;
            });
            long total = rows.stream().mapToLong(DefectReasonItem::getQuantity).sum();
            for (DefectReasonItem row : rows) {
                row.setRatio(calcRate(row.getQuantity(), total));
            }
            return rows;
        } catch (DataAccessException ex) {
            log.warn("大屏不良原因查询降级为空列表: {}", ex.getMessage());
            return List.of();
        }
    }

    /** 查询各车间工单汇总，供地图节点指标绑定。 */
    public List<WorkshopOrderStats> listWorkshopOrderStats() {
        String sql = """
                SELECT COALESCE(ws.workshop_name, '默认车间') AS workshop_name,
                       COUNT(w.id) AS order_count,
                       COALESCE(SUM(w.plan_quantity), 0) AS plan_qty,
                       COALESCE(SUM(w.finish_quantity), 0) AS finish_qty,
                       COALESCE(SUM(w.defect_quantity), 0) AS defect_qty
                FROM prod_work_order w
                LEFT JOIN base_workshop ws ON ws.id = w.workshop_id AND ws.is_deleted = 0
                WHERE w.is_deleted = 0
                GROUP BY w.workshop_id, ws.workshop_name
                ORDER BY plan_qty DESC
                """;
        try {
            return jdbcTemplate.query(sql, (rs, rowNum) -> new WorkshopOrderStats(
                    rs.getString("workshop_name"),
                    rs.getLong("order_count"),
                    rs.getLong("plan_qty"),
                    rs.getLong("finish_qty"),
                    rs.getLong("defect_qty")));
        } catch (DataAccessException ex) {
            log.warn("大屏车间工单分布查询降级为空列表: {}", ex.getMessage());
            return List.of();
        }
    }

    /** 查询生产订单进度明细（供 POI Excel 工作表 1）。 */
    public List<WorkOrderProgressRow> listWorkOrderProgressRows(int limit) {
        String sql = """
                SELECT work_order_no, product_name, batch_no, plan_quantity,
                       finish_quantity, defect_quantity, order_status
                FROM prod_work_order
                WHERE is_deleted = 0
                ORDER BY update_time DESC, id DESC
                LIMIT :limit
                """;
        try {
            return jdbcTemplate.query(sql, new MapSqlParameterSource("limit", limit), (rs, rowNum) ->
                    new WorkOrderProgressRow(
                            rs.getString("work_order_no"),
                            rs.getString("product_name"),
                            StringUtils.defaultIfBlank(rs.getString("batch_no"), "-"),
                            rs.getLong("plan_quantity"),
                            rs.getLong("finish_quantity"),
                            rs.getLong("defect_quantity"),
                            mapWorkOrderStatus(rs.getInt("order_status"))));
        } catch (DataAccessException ex) {
            log.warn("POI 工单进度查询降级为空列表: {}", ex.getMessage());
            return List.of();
        }
    }

    /** 查询计件工资结算汇总（供 POI Excel 工作表 2）。 */
    public List<WageSummaryRow> listWageSummaryRows(int limit) {
        String sql = """
                SELECT settlement_no, period_start, period_end,
                       total_qualified_quantity, total_defect_quantity,
                       total_amount_basis, settlement_status
                FROM wage_settlement
                WHERE is_deleted = 0
                ORDER BY period_end DESC, id DESC
                LIMIT :limit
                """;
        try {
            return jdbcTemplate.query(sql, new MapSqlParameterSource("limit", limit), (rs, rowNum) -> {
                String period = rs.getDate("period_start") + " ~ " + rs.getDate("period_end");
                double amountYuan = BigDecimal.valueOf(rs.getLong("total_amount_basis"))
                        .divide(BigDecimal.valueOf(10_000L), 2, RoundingMode.HALF_UP)
                        .doubleValue();
                return new WageSummaryRow(
                        rs.getString("settlement_no"),
                        period,
                        rs.getBigDecimal("total_qualified_quantity").longValue(),
                        rs.getBigDecimal("total_defect_quantity").longValue(),
                        amountYuan,
                        mapWageStatus(rs.getInt("settlement_status")));
            });
        } catch (DataAccessException ex) {
            log.warn("POI 计件工资汇总查询降级为空列表: {}", ex.getMessage());
            return List.of();
        }
    }

    /** 查询单批次质量检验报告数据（供 POI Word 导出）。 */
    public QualityReportData findQualityReportData(String batchNo) {
        String trimmedBatch = StringUtils.trimToNull(batchNo);
        String headerSql = """
                SELECT q.id, q.inspection_no, q.batch_no,
                       COALESCE(p.product_name, '羽毛球成品') AS product_name,
                       q.sample_quantity, q.conclusion, q.disposition, q.inspected_at
                FROM quality_inspection_record q
                LEFT JOIN base_product p ON p.id = q.product_id AND p.is_deleted = 0
                WHERE q.is_deleted = 0
                """ + (trimmedBatch != null ? " AND q.batch_no = :batchNo " : "") + """
                ORDER BY q.inspected_at DESC, q.id DESC
                LIMIT 1
                """;
        try {
            MapSqlParameterSource params = new MapSqlParameterSource();
            if (trimmedBatch != null) {
                params.addValue("batchNo", trimmedBatch);
            }
            List<Map<String, Object>> headers = jdbcTemplate.queryForList(headerSql, params);
            if (headers.isEmpty()) {
                return new QualityReportData(
                        "QC-EMPTY",
                        StringUtils.defaultIfBlank(trimmedBatch, "暂无批次"),
                        "羽毛球成品",
                        0,
                        "暂无质检记录",
                        "请先在质量管理模块完成一次检验录入",
                        LocalDateTime.now().format(DATETIME_FMT),
                        List.of());
            }
            Map<String, Object> h = headers.get(0);
            Long recordId = ((Number) h.get("id")).longValue();
            String itemSql = """
                    SELECT item_code_snapshot, item_name_snapshot, standard_value_snapshot,
                           measured_value, judgment_result, defect_description
                    FROM quality_inspection_result
                    WHERE inspection_record_id = :recordId
                    ORDER BY sort_order ASC, id ASC
                    """;
            List<QualityItemRow> items = jdbcTemplate.query(
                    itemSql,
                    new MapSqlParameterSource("recordId", recordId),
                    (rs, rowNum) -> new QualityItemRow(
                            rs.getString("item_code_snapshot"),
                            rs.getString("item_name_snapshot"),
                            rs.getString("standard_value_snapshot"),
                            rs.getString("measured_value"),
                            rs.getString("judgment_result"),
                            rs.getString("defect_description")));

            Object inspectedAtObj = h.get("inspected_at");
            String inspectedAt = inspectedAtObj instanceof LocalDateTime ldt
                    ? ldt.format(DATETIME_FMT)
                    : (inspectedAtObj == null ? "-" : inspectedAtObj.toString());

            return new QualityReportData(
                    String.valueOf(h.get("inspection_no")),
                    String.valueOf(h.get("batch_no")),
                    String.valueOf(h.get("product_name")),
                    ((Number) h.get("sample_quantity")).intValue(),
                    h.get("conclusion") == null ? "待判定" : String.valueOf(h.get("conclusion")),
                    h.get("disposition") == null ? "按标准放行流程处理" : String.valueOf(h.get("disposition")),
                    inspectedAt,
                    items);
        } catch (DataAccessException ex) {
            log.warn("POI 质检报告查询降级为空模版: {}", ex.getMessage());
            return new QualityReportData(
                    "QC-FALLBACK",
                    StringUtils.defaultIfBlank(trimmedBatch, "N/A"),
                    "羽毛球成品",
                    0,
                    "暂不可用",
                    "当前查询环境未初始化质检表",
                    LocalDateTime.now().format(DATETIME_FMT),
                    List.of());
        }
    }

    private BigDecimal calcRate(long numerator, long denominator) {
        if (denominator <= 0L || numerator <= 0L) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(numerator * 100.0 / denominator).setScale(2, RoundingMode.HALF_UP);
    }

    private String mapWorkOrderStatus(int status) {
        return switch (status) {
            case 0 -> "已创建";
            case 1 -> "已下达";
            case 2 -> "生产中";
            case 3 -> "暂停";
            case 4 -> "已完工";
            case 5 -> "已关闭";
            case 6 -> "已作废";
            default -> "未知(" + status + ")";
        };
    }

    private String mapWageStatus(int status) {
        return switch (status) {
            case 0 -> "草稿";
            case 1 -> "待审核";
            case 2 -> "已审核";
            case 3 -> "已驳回";
            default -> "未知(" + status + ")";
        };
    }

    public record WorkshopOrderStats(
            String workshopName,
            long orderCount,
            long planQuantity,
            long finishQuantity,
            long defectQuantity) {
    }
}
