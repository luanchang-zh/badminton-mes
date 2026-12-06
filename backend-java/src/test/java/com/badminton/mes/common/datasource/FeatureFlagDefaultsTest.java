package com.badminton.mes.common.datasource;

import java.time.Duration;

import com.badminton.mes.common.cache.MemcachedProperties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 两个 Feature Flag 的默认值验证：默认必须关闭。
 *
 * <p>这是「改造后系统行为与改造前等价」的前提。若有人把默认值改成 {@code true}，
 * 未配置从库的环境会在启动时尝试连接从库并失败，本测试会立即拦住。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@DisplayName("Feature Flag 默认值")
class FeatureFlagDefaultsTest {

    @Test
    @DisplayName("读写分离默认关闭")
    void readWriteRoutingDisabledByDefault() {
        ReadWriteRoutingProperties properties = new ReadWriteRoutingProperties();

        assertThat(properties.isEnabled()).isFalse();
    }

    @Test
    @DisplayName("Memcached 缓存默认关闭")
    void memcachedDisabledByDefault() {
        MemcachedProperties properties = new MemcachedProperties();

        assertThat(properties.isEnabled()).isFalse();
    }

    @Test
    @DisplayName("缓存默认 TTL 与超时有合理默认值，不依赖配置项存在")
    void memcachedHasSaneDefaults() {
        MemcachedProperties properties = new MemcachedProperties();

        assertThat(properties.getDefaultTtl()).isEqualTo(Duration.ofMinutes(5));
        assertThat(properties.getOperationTimeout()).isEqualTo(Duration.ofMillis(500));
        assertThat(properties.getServers()).isNotBlank();
    }

    @Test
    @DisplayName("从库连接池默认参数可用")
    void routingHasSaneDefaults() {
        ReadWriteRoutingProperties properties = new ReadWriteRoutingProperties();

        assertThat(properties.getSlaveMaximumPoolSize()).isPositive();
        assertThat(properties.getSlaveDriverClassName()).isEqualTo("com.mysql.cj.jdbc.Driver");
    }
}
