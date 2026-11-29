package com.badminton.mes.common.cache;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Memcached 缓存装配。
 *
 * <p>分两个分支装配，由 {@code mes.cache.memcached.enabled} 决定：
 * <ul>
 *   <li>{@code false}（默认）：装配 {@link NoOpMemcachedCacheClient}，
 *       业务调用缓存时等价于直查数据库，行为与接入缓存前完全一致；</li>
 *   <li>{@code true}：装配真实 XMemcached 客户端（W2 实现）。</li>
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
}
