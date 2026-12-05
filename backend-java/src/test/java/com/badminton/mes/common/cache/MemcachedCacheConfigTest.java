package com.badminton.mes.common.cache;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Memcached 装配的开关分支验证。
 *
 * <p>重点验证 {@code enabled=true} 时容器中**必须**存在 {@link MemcachedCacheClient}——
 * 否则开关一旦打开，所有注入该类型的 bean 都会因找不到实现而启动失败，
 * 这个开关就变成「一开就炸」。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@DisplayName("Memcached 缓存装配")
class MemcachedCacheConfigTest {

    /**
     * 只加载配置类，不启动完整应用上下文。
     *
     * <p>额外注册 ObjectMapper：真实客户端在 enabled=true 时需要它做 JSON 序列化，
     * 而 ApplicationContextRunner 不做组件扫描、也不会自动装配 Jackson。
     */
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(MemcachedCacheConfig.class)
            .withBean(tools.jackson.databind.ObjectMapper.class);

    @Test
    @DisplayName("开关缺失时装配空实现")
    void defaultsToNoOpWhenPropertyMissing() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MemcachedCacheClient.class);
            assertThat(context.getBean(MemcachedCacheClient.class))
                    .isInstanceOf(NoOpMemcachedCacheClient.class);
        });
    }

    @Test
    @DisplayName("开关显式关闭时装配空实现")
    void assemblesNoOpWhenDisabled() {
        contextRunner
                .withPropertyValues("mes.cache.memcached.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(MemcachedCacheClient.class);
                    assertThat(context.getBean(MemcachedCacheClient.class))
                            .isInstanceOf(NoOpMemcachedCacheClient.class);
                });
    }

    @Test
    @DisplayName("开关打开时仍必须存在缓存客户端，否则注入方启动失败")
    void assemblesClientWhenEnabled() {
        contextRunner
                .withPropertyValues("mes.cache.memcached.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(MemcachedCacheClient.class);
                    // W2 会替换为真实 XMemcached 实现；此处只要求「有实现且数量唯一」。
                    assertThat(context.getBean(MemcachedCacheClient.class)).isNotNull();
                });
    }

    @Test
    @DisplayName("配置项能正确绑定到属性类")
    void bindsProperties() {
        contextRunner
                .withPropertyValues(
                        "mes.cache.memcached.enabled=true",
                        "mes.cache.memcached.servers=127.0.0.1:11211",
                        "mes.cache.memcached.default-ttl=10m")
                .run(context -> {
                    MemcachedProperties properties = context.getBean(MemcachedProperties.class);
                    assertThat(properties.isEnabled()).isTrue();
                    assertThat(properties.getServers()).isEqualTo("127.0.0.1:11211");
                    assertThat(properties.getDefaultTtl()).hasMinutes(10);
                });
    }
}
