package com.badminton.mes.module.report.config;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * report-service 的只读数据源配置：单连接池直连从库。
 *
 * <p><b>为什么不用读写分离路由：</b>
 * {@code report-service} 的全部查询都是只读的，不需要「按事务决定走哪个库」。
 * 直接配一个指向从库的连接池，比引入路由数据源更简单、连接池也更小，
 * 还避免了两套池在报表高峰时互相挤占。
 *
 * <p><b>为什么单独建 {@link NamedParameterJdbcTemplate}：</b>
 * 主应用的模板绑定在路由数据源上；report 进程里那条链路不存在，
 * 必须显式把模板挂到本类的只读数据源上，否则 JdbcTemplate 会找不到 DataSource。
 *
 * <p><b>启用条件：</b>仅在 {@code spring.profiles.active=report} 时生效
 * （通过 {@code report.datasource.url} 是否存在来判断）。
 * 主应用不加载本配置，避免与它自己的数据源冲突。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@Configuration
@ConditionalOnProperty(name = "report.datasource.url")
public class ReportDataSourceConfig {

    /**
     * 只读数据源，指向 MySQL 从库。
     *
     * <p>连接池参数从配置读取，未配置时用一组保守的默认值：
     * 报表查询耗时较长、并发不高，池子过大会让数据库端连接数虚高。
     *
     * @param url 从库 JDBC URL
     * @param username 从库用户名
     * @param password 从库密码
     * @param driverClassName 驱动类名
     * @param maximumPoolSize 最大连接数
     * @param minimumIdle 最小空闲连接数
     * @return 只读数据源
     */
    @Bean
    public DataSource reportDataSource(
            @Value("${report.datasource.url}") String url,
            @Value("${report.datasource.username}") String username,
            @Value("${report.datasource.password}") String password,
            @Value("${report.datasource.driver-class-name:com.mysql.cj.jdbc.Driver}")
            String driverClassName,
            @Value("${report.datasource.hikari.maximum-pool-size:16}") int maximumPoolSize,
            @Value("${report.datasource.hikari.minimum-idle:4}") int minimumIdle) {

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(url);
        hikariConfig.setUsername(username);
        hikariConfig.setPassword(password);
        hikariConfig.setDriverClassName(driverClassName);
        hikariConfig.setMaximumPoolSize(maximumPoolSize);
        hikariConfig.setMinimumIdle(minimumIdle);
        // 池名带 report 前缀，便于在连接监控里与主应用的连接区分。
        hikariConfig.setPoolName("report-readonly-pool");
        // 只读连接标记：驱动会跳过写操作相关的准备，也能让数据库端更早发现误写。
        hikariConfig.setReadOnly(true);
        return new HikariDataSource(hikariConfig);
    }

    /**
     * 报表专用的命名参数模板。
     *
     * @param reportDataSource 只读数据源
     * @return 命名参数 JDBC 模板
     */
    @Bean
    public NamedParameterJdbcTemplate namedParameterJdbcTemplate(DataSource reportDataSource) {
        return new NamedParameterJdbcTemplate(reportDataSource);
    }
}
