package com.badminton.mes.common.datasource;

import java.io.Closeable;
import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;

/**
 * 可在上下文关闭时释放底层连接池的路由数据源。
 *
 * <p><b>为什么需要这个类：</b>{@link LazyConnectionDataSourceProxy} 继承自
 * {@link DelegatingDataSource}，而后者既不实现 {@link Closeable} 也不实现
 * {@code DisposableBean}。因此当它作为 {@code @Bean} 暴露时，Spring 无法推断出
 * 销毁方法，应用关闭时（含测试多上下文、热重启、优雅下线）主库与从库两个
 * {@code HikariDataSource} 都不会被 close，会残留连接池线程与物理连接。
 *
 * <p>本类在延迟代理的基础上实现 {@link Closeable}，把 {@link #close()} 转发给两个
 * 真实连接池，从而让 {@code @Bean(destroyMethod = "close")} 能够生效。
 *
 * <p>继承 {@link LazyConnectionDataSourceProxy} 而非另立包装层，是为了保持
 * 「连接延迟获取」这一关键语义——它是读写分离能够正确路由的前提。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
public class CloseableRoutingDataSource extends LazyConnectionDataSourceProxy implements Closeable {

    /** 主库连接池，关闭时需释放。 */
    private final DataSource masterDataSource;

    /** 从库连接池，关闭时需释放。 */
    private final DataSource slaveDataSource;

    /**
     * 构造可关闭的路由数据源。
     *
     * @param routingDataSource 目标路由数据源
     * @param masterDataSource  主库连接池
     * @param slaveDataSource   从库连接池
     */
    public CloseableRoutingDataSource(DataSource routingDataSource,
                                      DataSource masterDataSource,
                                      DataSource slaveDataSource) {
        super(routingDataSource);
        this.masterDataSource = masterDataSource;
        this.slaveDataSource = slaveDataSource;
        // 未取到物理连接时报告 auto-commit 为 true，与主库一致；
        // 不影响只读事务语义（只读标志由事务管理器通过 Connection.setReadOnly 施加）。
        setDefaultAutoCommit(true);
    }

    /**
     * 释放主库与从库连接池。
     *
     * <p>两个连接池都可能已被外部关闭，或本身不支持关闭，因此逐个判空并吞掉异常：
     * 关闭阶段的失败不应阻止应用正常退出。
     */
    @Override
    public void close() {
        closeQuietly(masterDataSource);
        closeQuietly(slaveDataSource);
    }

    /**
     * 尽力关闭一个连接池。
     *
     * @param dataSource 目标连接池，可为 {@code null}
     */
    private void closeQuietly(DataSource dataSource) {
        if (dataSource instanceof AutoCloseable autoCloseable) {
            try {
                autoCloseable.close();
            } catch (Exception ignored) {
                // 关闭失败不影响其他资源释放，也不应中断应用退出流程。
            }
        }
    }
}
