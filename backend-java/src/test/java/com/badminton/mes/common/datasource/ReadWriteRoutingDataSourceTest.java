package com.badminton.mes.common.datasource;

import java.lang.reflect.Method;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import javax.sql.DataSource;

/**
 * {@link ReadWriteRoutingDataSource} 的路由优先级验证。
 *
 * <p>通过反射直接调用受保护的 {@code determineCurrentLookupKey()}，
 * 避免为了测试而放宽生产代码的可见性。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@DisplayName("读写分离路由数据源")
class ReadWriteRoutingDataSourceTest {

    private final ReadWriteRoutingDataSource routingDataSource =
            new ReadWriteRoutingDataSource(mock(DataSource.class), mock(DataSource.class));

    @AfterEach
    void clearContext() {
        DataSourceContextHolder.clear();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("无任何上下文时默认走主库")
    void defaultsToMaster() {
        assertThat(determineLookupKey()).isEqualTo(DataSourceRouteKey.MASTER);
    }

    @Test
    @DisplayName("只读事务内的显式主库路由生效")
    void explicitMasterRouteWinsInReadOnlyTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);
        DataSourceContextHolder.set(DataSourceRouteKey.MASTER);

        assertThat(determineLookupKey()).isEqualTo(DataSourceRouteKey.MASTER);
    }

    @Test
    @DisplayName("写事务内的显式从库路由被覆盖为主库，避免连接被钉死在只读库")
    void writeTransactionOverridesExplicitSlaveRoute() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
        DataSourceContextHolder.set(DataSourceRouteKey.SLAVE);

        // LazyConnectionDataSourceProxy 只在事务内第一条 SQL 时确定目标库，
        // 若允许写事务的首个 SQL 走从库，整个事务的连接会被钉死到只读库。
        assertThat(determineLookupKey()).isEqualTo(DataSourceRouteKey.MASTER);
    }

    @Test
    @DisplayName("只读事务在无显式路由时走从库")
    void readOnlyTransactionRoutesToSlave() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);

        assertThat(determineLookupKey()).isEqualTo(DataSourceRouteKey.SLAVE);
    }

    @Test
    @DisplayName("写事务在无显式路由时走主库")
    void writeTransactionRoutesToMaster() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);

        assertThat(determineLookupKey()).isEqualTo(DataSourceRouteKey.MASTER);
    }

    @Test
    @DisplayName("显式标注只读时走从库")
    void explicitReadOnlyRoutesToSlave() {
        DataSourceContextHolder.set(DataSourceRouteKey.SLAVE);

        assertThat(determineLookupKey()).isEqualTo(DataSourceRouteKey.SLAVE);
    }

    /**
     * 反射调用受保护的路由决策方法。
     *
     * @return 路由键
     */
    private Object determineLookupKey() {
        try {
            Method method = ReadWriteRoutingDataSource.class
                    .getDeclaredMethod("determineCurrentLookupKey");
            method.setAccessible(true);
            return method.invoke(routingDataSource);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("调用 determineCurrentLookupKey 失败", exception);
        }
    }
}
