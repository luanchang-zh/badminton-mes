package com.badminton.mes.common.cache;

import java.io.IOException;

import net.rubyeye.xmemcached.MemcachedClient;
import net.rubyeye.xmemcached.XMemcachedClientBuilder;
import net.rubyeye.xmemcached.utils.AddrUtil;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Memcached 缓存装配。
 *
 * <p>由 {@code mes.cache.memcached.enabled} 决定装配哪个实现，<b>两个分支必须同时存在</b>，
 * 否则开关打开时容器里没有 {@link MemcachedCacheClient}，所有注入方都会启动失败：
 * <ul>
 *   <li>{@code false}（默认）：装配 {@link NoOpMemcachedCacheClient}，
 *       业务调用缓存时等价于直查数据库，行为与接入缓存前完全一致；</li>
 *   <li>{@code true}：装配 {@link XMemcachedCacheClient}。</li>
 * </ul>
 *
 * <p><b>为什么用 {@code matchIfMissing = true} 的 NoOp 分支：</b>
 * 无论配置项是否出现在 yml 中，容器里都必须存在一个 {@link MemcachedCacheClient}
 * 供业务模块注入。用「缺失即装配 NoOp」可以避免业务侧被迫使用
 * {@code @Autowired(required=false)} 或 {@code ObjectProvider} 这类防御性写法。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@Configuration
@EnableConfigurationProperties(MemcachedProperties.class)
public class MemcachedCacheConfig {

    private static final Logger logger = LoggerFactory.getLogger(MemcachedCacheConfig.class);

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
     * 缓存打开时创建 XMemcached 客户端。
     *
     * <p><b>启动不因 Memcached 不可用而失败：</b>{@code build()} 只创建客户端对象，
     * 连接在首次操作时按需建立，单节点不可用会触发重连而非抛异常。
     * 因此「Memcached 未启动」不会阻断应用启动，只会让缓存读写降级为未命中——
     * 这符合「缓存是弱依赖」的定位。
     *
     * <p><b>为什么用 {@code destroyMethod = "shutdown"}：</b>XMemcached 客户端持有
     * 后台 IO 线程与连接，必须显式关闭，否则上下文关闭或测试多上下文时会泄漏线程。
     *
     * @param properties 缓存配置
     * @param objectMapper JSON 序列化器（由 {@link #memcachedCacheClient} 使用，
     *                     此处仅为保持两个 Bean 的依赖关系显式化）
     * @return XMemcached 客户端
     * @throws IOException 客户端构建失败（地址格式非法等）
     */
    @Bean(destroyMethod = "shutdown")
    @ConditionalOnProperty(
            name = "mes.cache.memcached.enabled",
            havingValue = "true")
    public MemcachedClient memcachedClient(MemcachedProperties properties,
                                           tools.jackson.databind.ObjectMapper objectMapper)
            throws IOException {
        XMemcachedClientBuilder builder =
                new XMemcachedClientBuilder(AddrUtil.getAddresses(properties.getServers()));
        // 连接池：每个节点保持固定数量的长连接，避免高频操作反复建连。
        builder.setConnectionPoolSize(properties.getConnectionPoolSize());
        // 操作超时按「未命中」处理，避免缓存慢拖垮业务线程。
        builder.setOpTimeout(properties.getOperationTimeout().toMillis());
        // 关键：默认的 SerializingTranscoder 要求缓存对象实现 Serializable，
        // 而项目里的 VO 都是普通 POJO，不换 transcoder 会导致每次写缓存都失败、
        // 缓存永远不命中。
        //
        // 这里用 xmemcached 内置的 StringTranscoder：它只在协议层做 UTF-8 字串编解码，
        // 对值类型没有任何要求。JSON 序列化由 XMemcachedCacheClient 用 ObjectMapper
        // 完成（把对象转成 String 再存），因此不需要自定义 transcoder——
        // 自研 transcoder 反而容易踩 CachedData 容量等协议细节。
        builder.setTranscoder(new net.rubyeye.xmemcached.transcoders.StringTranscoder());
        MemcachedClient client = builder.build();
        logger.info("[Memcached 客户端已创建] servers: {}, poolSize: {}",
                properties.getServers(), properties.getConnectionPoolSize());
        return client;
    }

    /**
     * 缓存打开时装配基于 XMemcached 的缓存客户端。
     *
     * @param memcachedClient XMemcached 客户端（已配置 JSON transcoder）
     * @param properties      缓存配置
     * @param objectMapper    JSON 序列化器
     * @return 缓存客户端
     */
    @Bean
    @ConditionalOnProperty(
            name = "mes.cache.memcached.enabled",
            havingValue = "true")
    public MemcachedCacheClient memcachedCacheClient(MemcachedClient memcachedClient,
                                                     MemcachedProperties properties,
                                                     tools.jackson.databind.ObjectMapper objectMapper) {
        return new XMemcachedCacheClient(memcachedClient, properties, objectMapper);
    }
}
