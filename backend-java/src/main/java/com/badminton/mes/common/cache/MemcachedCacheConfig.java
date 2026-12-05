package com.badminton.mes.common.cache;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Memcached 缓存装配。
 *
 * <p>由 {@code mes.cache.memcached.enabled} 决定装配哪个实现，**两个分支必须同时存在**，
 * 否则开关打开时容器里没有 {@link MemcachedCacheClient}，所有注入方都会启动失败：
 * <ul>
 *   <li>{@code false}（默认）：装配 {@link NoOpMemcachedCacheClient}，
 *       业务调用缓存时等价于直查数据库，行为与接入缓存前完全一致；</li>
 *   <li>{@code true}：装配真实 XMemcached 客户端。</li>
 * </ul>
 *
 * <p><b>为什么用 {@code matchIfMissing = true} 的 NoOp 分支：</b>
 * 无论配置项是否出现在 yml 中，容器里都必须存在一个 {@link MemcachedCacheClient}
 * 供业务模块注入。用「缺失即装配 NoOp」可以避免业务侧被迫使用 {@code @Autowired(required=false)}
 * 或 {@code ObjectProvider} 这类防御性写法。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@Configuration
@EnableConfigurationProperties(MemcachedProperties.class)
public class MemcachedCacheConfig {

    /**
     * 缓存关闭时装配空实现（默认分支）。
     *
     * @return 空缓存客户端
     */
    @Bean
    @ConditionalOnProperty(
            name = "mes.cache.memcached.enabled",
            havingValue = "false",
            matchIfMissing = true)
    public MemcachedCacheClient noOpMemcachedCacheClient() {
        return new NoOpMemcachedCacheClient();
    }

    /**
     * 缓存打开时装配真实 XMemcached 客户端。
     *
     * <p>当前为占位实现：真实客户端（连接池、序列化、超时降级）在 W2 接入热点数据时
     * 随「写库更新缓存」的时机一起实现。此处先装配空实现而非留空，是为了让
     * {@code enabled=true} 时容器仍能启动——否则开关一旦打开，所有注入
     * {@link MemcachedCacheClient} 的 bean 都会因找不到实现而启动失败，
     * 这个开关就变成「一开就炸」。
     *
     * @param properties 缓存配置
     * @return 缓存客户端（W2 替换为真实实现）
     */
    @Bean
    @ConditionalOnProperty(
            name = "mes.cache.memcached.enabled",
            havingValue = "true")
    public MemcachedCacheClient memcachedCacheClient(MemcachedProperties properties) {
        // W2 待办：替换为 XMemcached 实现并在此处按 properties 建立连接池。
        // 现阶段返回空实现，保证开关可安全打开、行为仍等价于无缓存。
        return new NoOpMemcachedCacheClient();
    }
}
