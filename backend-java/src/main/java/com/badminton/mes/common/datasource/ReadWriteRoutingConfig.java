package com.badminton.mes.common.datasource;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;

/**
 * 读写分离装配：仅在 {@code mes.datasource.read-write-routing.enabled=true} 时生效。
 *
 * <p><b>为什么用 {@code @ConditionalOnProperty} 而不是在 Bean 内部判断：</b>
 * 开关关闭时本配置类整体不生效，Spring Boot 自动配置的 {@code DataSource} 保持原样，
 * 既有 {@code @DataJpaTest} 与 H2 测试的 Bean 拓扑完全不受影响。若改用 Bean 内
 * {@code if} 判断，容器中会多出一个包装过的 DataSource，测试上下文可能加载失败。
 *
 * <p><b>为什么自己构造 {@link HikariDataSource} 而不是复用自动配置的 Bean：</b>
 * 自动配置只提供一个 DataSource，无法同时充当「主库」和「从库」两个独立连接池。
 * 这里读取 {@link DataSourceProperties} 得到主库连接参数，再用同一套参数分别建立
 * 主库与从库连接池，从而完整保留 {@code application-dev.yml} 里的 URL、账号与驱动配置。
 *
 * <p><b>为什么必须套 {@link LazyConnectionDataSourceProxy}：</b>详见
 * {@link ReadWriteRoutingDataSource} 的类注释——不套延迟代理则路由完全失效。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@Configuration
@ConditionalOnProperty(
        name = "mes.datasource.read-write-routing.enabled",
        havingValue = "true")
public class ReadWriteRoutingConfig {

    /**
     * 创建并暴露路由数据源，取代自动配置的单库数据源。
     *
     * <p>必须标注 {@link Primary}：否则容器中存在两个 DataSource（自动配置的与本次创建的），
     * JPA 与 JdbcTemplate 的注入会产生歧义。
     *
     * @param dataSourceProperties      主库连接参数（来自 {@code spring.datasource.*}）
     * @param readWriteRoutingProperties 从库连接参数与开关
     * @return 包了延迟代理的路由数据源
     */
    @Bean
    @Primary
    public DataSource dataSource(DataSourceProperties dataSourceProperties,
                                 ReadWriteRoutingProperties readWriteRoutingProperties) {
        DataSource masterDataSource = buildMasterDataSource(dataSourceProperties);
        DataSource slaveDataSource = buildSlaveDataSource(readWriteRoutingProperties);

        ReadWriteRoutingDataSource routingDataSource =
                new ReadWriteRoutingDataSource(masterDataSource, slaveDataSource);

        // 关键：延迟到第一条 SQL 执行时才真正取出连接，
        // 使事务开启时还未来得及确定的读写意图可以被正确路由。
        LazyConnectionDataSourceProxy lazyProxy = new LazyConnectionDataSourceProxy(routingDataSource);
        // 与主库保持同一套只读事务行为，避免代理层提前把连接标记为只读而影响写操作。
        lazyProxy.setDefaultAutoCommit(true);
        return lazyProxy;
    }

    /**
     * 按 {@code spring.datasource.*} 构造主库连接池。
     *
     * @param properties 自动配置收集到的主库参数
     * @return 主库 Hikari 连接池
     */
    private DataSource buildMasterDataSource(DataSourceProperties properties) {
        HikariDataSource master = properties.initializeDataSourceBuilder()
                .type(HikariDataSource.class)
                .build();
        // 事务提交后再归还连接，避免连接提前回到池中被下一个请求复用而看到未提交数据。
        master.setAutoCommit(true);
        return master;
    }

    /**
     * 按 {@code mes.datasource.read-write-routing.slave-*} 构造从库连接池。
     *
     * @param properties 从库参数
     * @return 从库 Hikari 连接池
     */
    private DataSource buildSlaveDataSource(ReadWriteRoutingProperties properties) {
        HikariDataSource slave = new HikariDataSource();
        slave.setJdbcUrl(properties.getSlaveUrl());
        slave.setUsername(properties.getSlaveUsername());
        slave.setPassword(properties.getSlavePassword());
        slave.setDriverClassName(properties.getSlaveDriverClassName());
        slave.setMaximumPoolSize(properties.getSlaveMaximumPoolSize());
        // 从库只承载只读查询，连接数不需要与主库等量；空闲连接尽快释放。
        slave.setMinimumIdle(2);
        slave.setPoolName("mes-slave-pool");
        // 从库连接失败不应拖垮启动：允许延迟到首次真正查询时才暴露问题，
        // 便于「从库暂未就绪」的环境（如 W1 尚未完成复制配置）先启动主流程。
        slave.setInitializationFailTimeout(-1);
        return slave;
    }
}
