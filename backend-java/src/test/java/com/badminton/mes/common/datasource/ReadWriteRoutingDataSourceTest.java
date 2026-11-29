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
    @DisplayName("显式路由键优先于事务只读标志")
    void explicitRouteWins() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);
        DataSourceContextHolder.set(DataSourceRouteKey.MASTER);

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
