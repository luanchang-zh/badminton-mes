package com.badminton.mes.common.cache;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * {@link NoOpMemcachedCacheClient} 的降级语义验证。
 *
 * <p>重点确认「关闭缓存 = 无缓存」，即所有调用都退化为直查，且不抛异常。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@DisplayName("空缓存客户端")
class NoOpMemcachedCacheClientTest {

    private final NoOpMemcachedCacheClient cacheClient = new NoOpMemcachedCacheClient();

    @Test
    @DisplayName("读取永远未命中")
    void getAlwaysMisses() {
        assertThat(cacheClient.get("any-key", String.class)).isEmpty();
    }

    @Test
    @DisplayName("写入不抛异常且无副作用")
    void writeOperationsAreSilent() {
        assertThatCode(() -> {
            cacheClient.set("key", "value", Duration.ofMinutes(1));
            cacheClient.delete("key");
        }).doesNotThrowAnyException();

        // 写入后依然读不到，证明没有真实存储。
        assertThat(cacheClient.get("key", String.class)).isEmpty();
    }

    @Test
    @DisplayName("add 始终返回 false，让调用方回退到真实兜底")
    void addAlwaysReportsFailure() {
        assertThat(cacheClient.add("key", "value", Duration.ofMinutes(1))).isFalse();
    }

    @Test
    @DisplayName("getOrLoad 每次都调用 loader")
    void getOrLoadAlwaysCallsLoader() {
        AtomicInteger loadCount = new AtomicInteger();

        String first = cacheClient.getOrLoad("key", String.class, Duration.ofMinutes(1), () -> {
            loadCount.incrementAndGet();
            return "loaded";
        });
        String second = cacheClient.getOrLoad("key", String.class, Duration.ofMinutes(1), () -> {
            loadCount.incrementAndGet();
            return "loaded";
        });

        assertThat(first).isEqualTo("loaded");
        assertThat(second).isEqualTo("loaded");
        assertThat(loadCount.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("getOrLoad 原样返回 loader 的 null")
    void getOrLoadPropagatesNull() {
        String result = cacheClient.getOrLoad("key", String.class, Duration.ofMinutes(1), () -> null);

        assertThat(result).isNull();
    }

    @Test
    @DisplayName("ttl 为 null 时不报错")
    void acceptsNullTtl() {
        assertThatCode(() -> {
            cacheClient.set("key", "value", null);
            cacheClient.add("key", "value", null);
            cacheClient.getOrLoad("key", String.class, null, () -> "value");
        }).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("接口返回类型是 Optional，调用方无需判断 null")
    void getReturnsOptionalNotNull() {
        Optional<String> result = cacheClient.get("missing", String.class);

        assertThat(result).isNotNull().isEmpty();
    }
}
