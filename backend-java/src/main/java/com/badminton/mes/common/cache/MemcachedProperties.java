package com.badminton.mes.common.cache;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Memcached 配置项，对应 {@code mes.cache.memcached.*}。
 *
 * <p>默认关闭：{@link #isEnabled()} 为 {@code false} 时装配空实现
 * {@link NoOpMemcachedCacheClient}，缓存调用全部退化为直查数据库，
 * 保证未接入缓存的模块行为与改造前一致。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@ConfigurationProperties(prefix = "mes.cache.memcached")
public class MemcachedProperties {

    /** 是否启用真实 Memcached 客户端，默认关闭。 */
    private boolean enabled = false;

    /**
     * Memcached 服务地址，多个节点用逗号分隔。
     *
     * <p>默认指向 compose 里的容器别名，宿主机直连时改成本地端口。
     */
    private String servers = "memcached:11211";

    /** 未显式指定过期时间时的默认 TTL。 */
    private Duration defaultTtl = Duration.ofMinutes(5);

    /** 操作超时时间，超时后按缓存未命中处理，不阻塞主业务。 */
    private Duration operationTimeout = Duration.ofMillis(500);

    /**
     * 每个 Memcached 节点的长连接数。
     *
     * <p>固定连接池避免高频操作反复建连；课设数据量下 4 条足够，
     * 压测时可按并发量上调。
     */
    private int connectionPoolSize = 4;

    /**
     * 是否启用真实 Memcached 客户端。
     *
     * @return true 启用
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 设置是否启用真实 Memcached 客户端。
     *
     * @param enabled 启用标志
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * 读取 Memcached 服务地址。
     *
     * @return 逗号分隔的服务地址
     */
    public String getServers() {
        return servers;
    }

    /**
     * 设置 Memcached 服务地址。
     *
     * @param servers 逗号分隔的服务地址
     */
    public void setServers(String servers) {
        this.servers = servers;
    }

    /**
     * 读取默认 TTL。
     *
     * @return 默认过期时间
     */
    public Duration getDefaultTtl() {
        return defaultTtl;
    }

    /**
     * 设置默认 TTL。
     *
     * @param defaultTtl 默认过期时间
     */
    public void setDefaultTtl(Duration defaultTtl) {
        this.defaultTtl = defaultTtl;
    }

    /**
     * 读取操作超时时间。
     *
     * @return 操作超时时间
     */
    public Duration getOperationTimeout() {
        return operationTimeout;
    }

    /**
     * 设置操作超时时间。
     *
     * @param operationTimeout 操作超时时间
     */
    public void setOperationTimeout(Duration operationTimeout) {
        this.operationTimeout = operationTimeout;
    }

    /**
     * 读取每节点长连接数。
     *
     * @return 连接数
     */
    public int getConnectionPoolSize() {
        return connectionPoolSize;
    }

    /**
     * 设置每节点长连接数。
     *
     * @param connectionPoolSize 连接数
     */
    public void setConnectionPoolSize(int connectionPoolSize) {
        this.connectionPoolSize = connectionPoolSize;
    }
}
