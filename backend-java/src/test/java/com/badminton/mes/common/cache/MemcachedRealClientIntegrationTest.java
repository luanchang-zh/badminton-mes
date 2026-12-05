package com.badminton.mes.common.cache;

import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实 Memcached 客户端的行为验证（需要运行中的 Memcached）。
 *
 * <p>为什么必须单独测：{@link NoOpMemcachedCacheClient} 的行为与真实实现差异很大
 * （空实现永远未命中、add 恒返回 false），单测无法证明真实客户端能连通、
 * 能序列化、能正确过期。只有连上真实实例才能验证这些。
 *
 * <p>运行方式：
 * <pre>
 * docker compose -f deploy/phase1/docker-compose.phase1.yml up -d memcached
 * ./gradlew integrationTest --tests '*MemcachedRealClientIntegrationTest'
 * </pre>
 * 默认连接 {@code 127.0.0.1:11211}，可用 {@code MES_MEMCACHED_TEST_SERVERS} 覆盖。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@Tag("integration")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("真实 Memcached 客户端")
class MemcachedRealClientIntegrationTest {

    /** 测试用键前缀，避免与其他数据冲突。 */
    private static final String KEY_PREFIX = "mes:it:cache:";

    private MemcachedCacheClient cacheClient;

    private MemcachedProperties properties;

    private MemcachedCacheConfig config;

    /** 保存客户端引用，供 AfterAll 关闭，避免每调用一次就新建一个客户端造成线程泄漏。 */
    private net.rubyeye.xmemcached.MemcachedClient rawClient;

    @BeforeAll
    void startClient() throws Exception {
        properties = new MemcachedProperties();
        properties.setEnabled(true);
        properties.setServers(System.getenv().getOrDefault(
                "MES_MEMCACHED_TEST_SERVERS", "127.0.0.1:11211"));
        properties.setDefaultTtl(Duration.ofMinutes(1));
        properties.setOperationTimeout(Duration.ofMillis(1000));
        properties.setConnectionPoolSize(2);

        config = new MemcachedCacheConfig();
        rawClient = config.memcachedClient(properties);
        cacheClient = config.memcachedCacheClient(rawClient, properties);
    }

    @AfterAll
    void stopClient() throws Exception {
        // 显式关闭，验证 shutdown 能被安全调用（与 Spring 上下文关闭路径一致）。
        if (rawClient != null) {
            rawClient.shutdown();
        }
    }

    @Test
    @DisplayName("写入后能读回同一对象")
    void setThenGet() {
        String key = KEY_PREFIX + "string";
        cacheClient.set(key, "hello-memcached", Duration.ofMinutes(1));

        Optional<String> cached = cacheClient.get(key, String.class);

        assertThat(cached).contains("hello-memcached");
        cacheClient.delete(key);
    }

    @Test
    @DisplayName("读不存在的键返回空而不是抛异常")
    void getMissingReturnsEmpty() {
        Optional<String> cached = cacheClient.get(KEY_PREFIX + "not-exists-" + System.nanoTime(),
                String.class);

        assertThat(cached).isEmpty();
    }

    @Test
    @DisplayName("add 首次成功，重复 add 返回 false 且不覆盖原值")
    void addIsIdempotent() {
        String key = KEY_PREFIX + "add-" + System.nanoTime();

        assertThat(cacheClient.add(key, "first", Duration.ofMinutes(1))).isTrue();
        assertThat(cacheClient.add(key, "second", Duration.ofMinutes(1))).isFalse();
        assertThat(cacheClient.get(key, String.class)).contains("first");

        cacheClient.delete(key);
    }

    @Test
    @DisplayName("getOrLoad 首次回源并回填，第二次直接命中不再回源")
    void getOrLoadCachesAfterFirstLoad() {
        String key = KEY_PREFIX + "load-" + System.nanoTime();
        int[] loadCount = {0};

        String first = cacheClient.getOrLoad(key, String.class, Duration.ofMinutes(1), () -> {
            loadCount[0]++;
            return "loaded-value";
        });
        String second = cacheClient.getOrLoad(key, String.class, Duration.ofMinutes(1), () -> {
            loadCount[0]++;
            return "should-not-be-used";
        });

        assertThat(first).isEqualTo("loaded-value");
        assertThat(second).isEqualTo("loaded-value");
        assertThat(loadCount[0]).isEqualTo(1);

        cacheClient.delete(key);
    }

    @Test
    @DisplayName("delete 后立即读不到")
    void deleteRemovesKey() {
        String key = KEY_PREFIX + "del-" + System.nanoTime();
        cacheClient.set(key, "to-be-deleted", Duration.ofMinutes(1));
        assertThat(cacheClient.get(key, String.class)).isPresent();

        cacheClient.delete(key);

        assertThat(cacheClient.get(key, String.class)).isEmpty();
    }

    @Test
    @DisplayName("缓存类型不匹配时按未命中处理，不抛 ClassCastException")
    void typeMismatchFallsBackToMiss() {
        String key = KEY_PREFIX + "type-" + System.nanoTime();
        cacheClient.set(key, 12345, Duration.ofMinutes(1));

        // 存的是 Integer，按 String 读应降级为未命中而不是抛异常。
        Optional<String> cached = cacheClient.get(key, String.class);

        assertThat(cached).isEmpty();
    }
}
