package com.badminton.mes.common.datasource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 读写分离真实路由验证（需要运行中的 MySQL 主从）。
 *
 * <p>这是唯一能证明「路由真的生效」的测试：单测只能验证
 * {@code determineCurrentLookupKey} 返回了正确的键，但无法证明 Spring 事务、
 * 延迟代理与连接池合在一起后，SQL 确实落在不同实例上。
 *
 * <p>验证手段：用 {@code @@server_id} 读取当前连接实际命中的实例。
 * 主库为 1、从库为 2，这是 MySQL 全局唯一标识，无法伪造。
 *
 * <p>运行方式（需先启动 compose 里的 mysql-master / mysql-slave）：
 * <pre>
 * MES_DATASOURCE_RW_ENABLED=true \
 * MES_DB_URL=jdbc:mysql://127.0.0.1:13307/badminton_mes... \
 * MES_DB_SLAVE_URL=jdbc:mysql://127.0.0.1:13308/badminton_mes... \
 * ./gradlew integrationTest --tests '*ReadWriteRoutingIntegrationTest'
 * </pre>
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@Tag("integration")
@SpringBootTest(properties = {
        "mes.datasource.read-write-routing.enabled=true",
        "spring.flyway.enabled=false"
})
@DisplayName("读写分离真实路由")
class ReadWriteRoutingIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @AfterEach
    void clearRoute() {
        DataSourceContextHolder.clear();
    }

    /**
     * 读取当前连接命中的 MySQL 实例标识。
     *
     * @return 1 表示主库，2 表示从库
     */
    private int currentServerId() {
        Integer serverId = jdbcTemplate.queryForObject("SELECT @@server_id", Integer.class);
        assertThat(serverId).isNotNull();
        return serverId;
    }

    @Test
    @DisplayName("无事务无标注的普通查询走主库")
    void plainQueryHitsMaster() {
        assertThat(currentServerId()).isEqualTo(1);
    }

    @Test
    @DisplayName("只读事务的查询走从库")
    void readOnlyTransactionHitsSlave() {
        TransactionTemplate readOnlyTemplate = new TransactionTemplate(
                transactionTemplate.getTransactionManager());
        readOnlyTemplate.setReadOnly(true);

        Integer serverId = readOnlyTemplate.execute(status -> {
            status.setRollbackOnly();
            return currentServerId();
        });

        assertThat(serverId).isEqualTo(2);
    }

    @Test
    @DisplayName("写事务的查询走主库")
    void writeTransactionHitsMaster() {
        Integer serverId = transactionTemplate.execute(status -> {
            status.setRollbackOnly();
            return currentServerId();
        });
        // 上面的 transactionTemplate 默认 readOnly=false，应命中主库。
        assertThat(serverId).isEqualTo(1);
    }

    @Test
    @DisplayName("显式 @ReadOnlyRoute 语义的路由键能把查询打到从库")
    void explicitSlaveRouteHitsSlave() {
        DataSourceContextHolder.set(DataSourceRouteKey.SLAVE);
        assertThat(currentServerId()).isEqualTo(2);
    }

}
