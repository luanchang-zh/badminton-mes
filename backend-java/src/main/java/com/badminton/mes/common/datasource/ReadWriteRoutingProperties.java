package com.badminton.mes.common.datasource;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 读写分离配置项，对应 {@code mes.datasource.read-write-routing.*}。
 *
 * <p>默认全部关闭：{@link #isEnabled()} 为 {@code false} 时不会创建任何路由数据源，
 * Spring Boot 的自动配置数据源保持原样，保证既有测试与本地开发行为不变。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@Component
@ConfigurationProperties(prefix = "mes.datasource.read-write-routing")
public class ReadWriteRoutingProperties {

    /** 是否启用读写分离路由，默认关闭。 */
    private boolean enabled = false;

    /** 从库 JDBC 地址，仅在 {@code enabled=true} 时使用。 */
    private String slaveUrl;

    /** 从库用户名。 */
    private String slaveUsername;

    /** 从库密码。 */
    private String slavePassword;

    /** 从库 JDBC 驱动类名，与主库保持一致即可。 */
    private String slaveDriverClassName = "com.mysql.cj.jdbc.Driver";

    /** 从库连接池最大连接数。 */
    private int slaveMaximumPoolSize = 10;

    /**
     * 是否启用读写分离。
     *
     * @return true 启用
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 设置是否启用读写分离。
     *
     * @param enabled 启用标志
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * 读取从库 JDBC 地址。
     *
     * @return 从库 JDBC 地址
     */
    public String getSlaveUrl() {
        return slaveUrl;
    }

    /**
     * 设置从库 JDBC 地址。
     *
     * @param slaveUrl 从库 JDBC 地址
     */
    public void setSlaveUrl(String slaveUrl) {
        this.slaveUrl = slaveUrl;
    }

    /**
     * 读取从库用户名。
     *
     * @return 从库用户名
     */
    public String getSlaveUsername() {
        return slaveUsername;
    }

    /**
     * 设置从库用户名。
     *
     * @param slaveUsername 从库用户名
     */
    public void setSlaveUsername(String slaveUsername) {
        this.slaveUsername = slaveUsername;
    }

    /**
     * 读取从库密码。
     *
     * @return 从库密码
     */
    public String getSlavePassword() {
        return slavePassword;
    }

    /**
     * 设置从库密码。
     *
     * @param slavePassword 从库密码
     */
    public void setSlavePassword(String slavePassword) {
        this.slavePassword = slavePassword;
    }

    /**
     * 读取从库驱动类名。
     *
     * @return 从库驱动类名
     */
    public String getSlaveDriverClassName() {
        return slaveDriverClassName;
    }

    /**
     * 设置从库驱动类名。
     *
     * @param slaveDriverClassName 从库驱动类名
     */
    public void setSlaveDriverClassName(String slaveDriverClassName) {
        this.slaveDriverClassName = slaveDriverClassName;
    }

    /**
     * 读取从库连接池最大连接数。
     *
     * @return 最大连接数
     */
    public int getSlaveMaximumPoolSize() {
        return slaveMaximumPoolSize;
    }

    /**
     * 设置从库连接池最大连接数。
     *
     * @param slaveMaximumPoolSize 最大连接数
     */
    public void setSlaveMaximumPoolSize(int slaveMaximumPoolSize) {
        this.slaveMaximumPoolSize = slaveMaximumPoolSize;
    }
}
