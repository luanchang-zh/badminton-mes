package com.badminton.mes.rmi.server;

import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.badminton.mes.rmi.api.RmiPieceRateRuleDTO;
import org.apache.commons.lang3.Validate;

/**
 * 直连 MySQL 主库查询 {@code wage_piece_rate_rule} 的轻量 JDBC DAO。
 *
 * <p>计件规则直接决定工资金额，必须保证与主库实时一致，不走从库也不加 Memcached 缓存。
 */
public class PieceRateRuleJdbcDao implements PieceRateRuleProvider {

    private final String jdbcUrl;
    private final String username;
    private final String password;

    public PieceRateRuleJdbcDao(String jdbcUrl, String username, String password) {
        this.jdbcUrl = Validate.notBlank(jdbcUrl, "MES_DB_URL 不能为空");
        this.username = Validate.notBlank(username, "MES_DB_USERNAME 不能为空");
        this.password = password == null ? "" : password;
    }

    @Override
    public List<RmiPieceRateRuleDTO> findCandidates(Set<Long> processIds, LocalDate periodStart, LocalDate periodEnd) {
        if (processIds == null || processIds.isEmpty()) {
            return List.of();
        }
        String placeholders = processIds.stream().map(id -> "?").collect(Collectors.joining(","));
        String sql = "SELECT id, process_id, product_id, unit_price_basis, defect_deduction_rate, "
                + "effective_start, effective_end "
                + "FROM wage_piece_rate_rule "
                + "WHERE status = 1 AND is_deleted = 0 "
                + "AND process_id IN (" + placeholders + ") "
                + "AND effective_start <= ? "
                + "AND (effective_end IS NULL OR effective_end >= ?)";

        List<RmiPieceRateRuleDTO> results = new ArrayList<>();
        try (Connection conn = DriverManager.getConnection(jdbcUrl, username, password);
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            int idx = 1;
            for (Long processId : processIds) {
                stmt.setLong(idx++, processId);
            }
            stmt.setDate(idx++, Date.valueOf(periodEnd));
            stmt.setDate(idx, Date.valueOf(periodStart));

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    RmiPieceRateRuleDTO dto = new RmiPieceRateRuleDTO();
                    dto.setRuleId(rs.getLong("id"));
                    dto.setProcessId(rs.getLong("process_id"));
                    long prodId = rs.getLong("product_id");
                    dto.setProductId(rs.wasNull() ? null : prodId);
                    dto.setUnitPriceBasis(rs.getLong("unit_price_basis"));
                    dto.setDefectDeductionRate(rs.getInt("defect_deduction_rate"));
                    Date start = rs.getDate("effective_start");
                    Date end = rs.getDate("effective_end");
                    dto.setEffectiveStart(start == null ? null : start.toLocalDate());
                    dto.setEffectiveEnd(end == null ? null : end.toLocalDate());
                    results.add(dto);
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("查询主库计件规则失败: " + ex.getMessage(), ex);
        }
        return results;
    }
}
