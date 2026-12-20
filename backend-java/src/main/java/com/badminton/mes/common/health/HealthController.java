package com.badminton.mes.common.health;

import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 容器与网关通用健康检查端点（{@code GET /healthz}）。
 *
 * <p>位于 {@code com.badminton.mes.common} 包下，主后端、{@code report-service} 与
 * {@code rag-service} 均可自动加载；路径不在 {@code /api/**} 下，天然免鉴权且不记入
 * {@code perf.log}，避免健康探针产生 401 假告警污染运维指标。
 */
@RestController
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);
    private static final int DB_VALID_TIMEOUT_SECONDS = 2;

    private final ObjectProvider<DataSource> dataSourceProvider;

    public HealthController(ObjectProvider<DataSource> dataSourceProvider) {
        this.dataSourceProvider = dataSourceProvider;
    }

    @GetMapping("/healthz")
    public ResponseEntity<Map<String, Object>> healthz() {
        Map<String, Object> body = new LinkedHashMap<>();
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            body.put("status", "UP");
            body.put("db", "N/A");
            return ResponseEntity.ok(body);
        }

        try (Connection connection = dataSource.getConnection()) {
            if (connection.isValid(DB_VALID_TIMEOUT_SECONDS)) {
                body.put("status", "UP");
                body.put("db", "UP");
                return ResponseEntity.ok(body);
            }
            body.put("status", "DOWN");
            body.put("db", "DOWN");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
        } catch (Exception ex) {
            log.warn("[健康检查失败] 数据库连通性校验异常: {}", ex.getMessage());
            body.put("status", "DOWN");
            body.put("db", "DOWN");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
        }
    }
}
