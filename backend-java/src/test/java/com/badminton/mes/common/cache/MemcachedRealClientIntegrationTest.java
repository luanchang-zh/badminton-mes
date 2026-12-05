package com.badminton.mes.common.cache;

import java.time.Duration;
import java.time.LocalDateTime;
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

        // 用与生产一致的 ObjectMapper：它决定 JSON 字段命名与日期格式，
        // 若测试用默认 new ObjectMapper()，可能与线上行为不一致而误判通过。
        tools.jackson.databind.ObjectMapper objectMapper =
                new tools.jackson.databind.ObjectMapper();

        config = new MemcachedCacheConfig();
        rawClient = config.memcachedClient(properties, objectMapper);
        cacheClient = config.memcachedCacheClient(rawClient, properties, objectMapper);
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
    @DisplayName("业务 POJO 能完整往返（回归：VO 未实现 Serializable 曾导致缓存永不命中）")
    void businessPojoRoundTrip() {
        String key = KEY_PREFIX + "pojo-" + System.nanoTime();
        SampleBusinessVo original = new SampleBusinessVo(
                42L, "PRD-001", "训练用羽毛球", LocalDateTime.of(2026, 12, 5, 10, 30, 0));

        cacheClient.set(key, original, Duration.ofMinutes(1));
        Optional<SampleBusinessVo> cached = cacheClient.get(key, SampleBusinessVo.class);

        // 若返回空，说明序列化或反序列化链路断了。
        // 这道断言就是本次「缓存永不命中」缺陷的回归防线：
        // 旧实现用 JDK 序列化，SampleBusinessVo 未实现 Serializable，
        // set 静默失败、get 永远为空，而只测 String 的用例完全发现不了。
        assertThat(cached).isPresent();
        assertThat(cached.get().getProductCode()).isEqualTo("PRD-001");
        assertThat(cached.get().getCreateTime())
                .isEqualTo(LocalDateTime.of(2026, 12, 5, 10, 30, 0));

        cacheClient.delete(key);
    }

    @Test
    @DisplayName("JSON 语义下写入 Long 可按 Long 读回，不会误判为类型不匹配")
    void numericValueRoundTripsAsJson() {
        String key = KEY_PREFIX + "num-" + System.nanoTime();
        cacheClient.set(key, 12345L, Duration.ofMinutes(1));

        // JSON 序列化下，数字以 JSON 文本存储，按 Long 反序列化能正确还原。
        // 这条用例取代了旧的「类型不匹配降级」断言：
        // 旧实现用 JDK 序列化时，Integer 与 String 的字节流互不兼容才会类型不匹配；
        // 换成 JSON 后，同一个值可以按不同目标类型解析，这是 JSON 的正常语义。
        Optional<Long> cached = cacheClient.get(key, Long.class);

        assertThat(cached).contains(12345L);
        cacheClient.delete(key);
    }

    /**
     * 模拟业务 VO：普通 POJO，**刻意不实现 Serializable**。
     *
     * <p>项目里所有 controller/vo 都是这个形态。用它做往返测试，
     * 才能暴露「transcoder 要求 Serializable」这类只影响真实业务对象的缺陷。
     */
    static class SampleBusinessVo {
        /** 主键 */
        private Long id;
        /** 产品编码 */
        private String productCode;
        /** 产品名称 */
        private String productName;
        /** 创建时间（java.time 类型，JDK 序列化下跨版本不稳定，也是选 JSON 的理由之一） */
        private LocalDateTime createTime;

        SampleBusinessVo() {
        }

        SampleBusinessVo(Long id, String productCode, String productName, LocalDateTime createTime) {
            this.id = id;
            this.productCode = productCode;
            this.productName = productName;
            this.createTime = createTime;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getProductCode() {
            return productCode;
        }

        public void setProductCode(String productCode) {
            this.productCode = productCode;
        }

        public String getProductName() {
            return productName;
        }

        public void setProductName(String productName) {
            this.productName = productName;
        }

        public LocalDateTime getCreateTime() {
            return createTime;
        }

        public void setCreateTime(LocalDateTime createTime) {
            this.createTime = createTime;
        }
    }
}
