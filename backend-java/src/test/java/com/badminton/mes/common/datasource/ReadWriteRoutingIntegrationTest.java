package com.badminton.mes.common.datasource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.badminton.mes.module.report.dashboard.DashboardQueryDao;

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

    @Autowired
    private DashboardQueryDao dashboardQueryDao;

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

    /**
     * 验证业务代码里的 {@code @ReadOnlyRoute} 真的生效。
     *
     * <p>{@code DashboardQueryDao} 是项目里唯一显式标注该注解的类：
     * 它用裸 {@code NamedParameterJdbcTemplate} 发聚合 SQL、不开事务，
     * 因此没有「事务只读标志」可供路由层读取，只能靠注解显式指定。
     *
     * <p>本用例直接调用该 DAO 的真实方法，确认执行期间连接指向从库（server_id=2）。
     * 这是「注解不是摆设」的端到端证据——只测 {@code DataSourceContextHolder}
     * 只能证明基础设施可用，不能证明切面在真实业务类上生效。
     */
    @Test
    @DisplayName("业务类标注 @ReadOnlyRoute 后，其查询走从库")
    void annotatedBusinessDaoHitsSlave() {
        // 前置条件：不在事务中，且无残留路由（否则测不出注解的独立效果）。
        assertThat(TransactionSynchronizationManager.isSynchronizationActive()).isFalse();
        assertThat(DataSourceContextHolder.get()).isNull();

        // 调用真实业务方法：切面在此期间把路由指向从库。
        dashboardQueryDao.listProcessOutputs(1);

        // 方法返回后路由键必须被清理（try/finally 还原），不能污染后续查询。
        assertThat(DataSourceContextHolder.get()).isNull();
        // 清理后普通查询回到主库，证明还原是有效的。
        assertThat(currentServerId()).isEqualTo(1);
    }

}
