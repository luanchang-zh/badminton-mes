package com.badminton.mes.common.cache;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.rubyeye.xmemcached.MemcachedClient;

/**
 * 基于 XMemcached 的缓存客户端实现。
 *
 * <p><b>序列化策略：JSON，不用 JDK 原生序列化。</b>
 * 配合 {@link JsonMemcachedTranscoder}，缓存里存的是 JSON 文本；
 * 本类持有 {@code ObjectMapper}，在拿到文本后按调用方传入的 {@code type} 反序列化。
 * 这样既避免了「VO 必须实现 Serializable」的隐性契约，也与项目里既有的
 * Redis 旁路缓存（{@code CraftCache}、{@code WorkOrderCache}）保持一致。
 *
 * <p><b>降级原则：缓存是弱依赖。</b>读取失败、写入失败、超时、序列化异常一律
 * 记录日志后按「未命中」或「静默失败」处理，绝不向上抛异常打断主业务。
 *
 * <p><b>为什么缓存异常不能上抛：</b>缓存的作用是提升性能，一旦它成为新的
 * 故障点，可用性反而比不用缓存更差。因此这里把「缓存不可用」等同于
 * 「缓存未命中」，业务回源数据库仍然正确。
 *
 * <p><b>写入失败必须留痕：</b>早期版本把写入异常只打一行 warn 且不含对象类型，
 * 导致「VO 未实现 Serializable」这类问题长期不可见（缓存一直不命中但测试全绿）。
 * 现在写入失败会打印「值的实际类型」，让这类缺陷能第一时间被发现。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
public class XMemcachedCacheClient implements MemcachedCacheClient {

    private static final Logger logger = LoggerFactory.getLogger(XMemcachedCacheClient.class);

    /** Memcached 客户端，连接池、超时与 transcoder 由配置类在创建时设定。 */
    private final MemcachedClient memcachedClient;

    /** 配置项，用于取默认 TTL。 */
    private final MemcachedProperties properties;

    /** JSON 序列化器，与 transcoder 配对完成对象与 JSON 文本的互转。 */
    private final tools.jackson.databind.ObjectMapper objectMapper;

    /**
     * 构造真实缓存客户端。
     *
     * @param memcachedClient 已配置好 JSON transcoder 的 XMemcached 客户端
     * @param properties      缓存配置
     * @param objectMapper    JSON 序列化器
     */
    public XMemcachedCacheClient(MemcachedClient memcachedClient,
                                 MemcachedProperties properties,
                                 tools.jackson.databind.ObjectMapper objectMapper) {
        this.memcachedClient = memcachedClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * 读取缓存值。
     *
     * <p>从 Memcached 取回的是 JSON 文本，这里按 {@code type} 反序列化。
     * 反序列化失败（例如缓存结构是旧版本）按未命中处理并删除脏键，
     * 避免调用方拿到半个对象或抛 {@code ClassCastException}。
     *
     * @param key 缓存键
     * @param type 值类型
     * @param <T> 值类型
     * @return 命中时返回值，未命中或缓存不可用时返回空
     */
    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        try {
            String json = memcachedClient.get(key);
            if (json == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(json, type));
        } catch (Exception exception) {
            logger.warn("[缓存读取失败] key: {}, 目标类型: {}, errorMessage: {}",
                    key, type.getName(), exception.getMessage());
            // 反序列化失败通常意味着缓存结构与代码版本不匹配，删掉让下次回源重建。
            delete(key);
            return Optional.empty();
        }
    }

    /**
     * 写入缓存，键已存在时覆盖。
     *
     * <p>先把对象序列化为 JSON 文本，再交给 transcoder 写入。
     * 序列化失败会打日志（含实际类型），这是发现「对象不可序列化」的关键线索。
     *
     * @param key 缓存键
     * @param value 缓存值
     * @param ttl 过期时间；为 {@code null} 时使用配置的默认值
     */
    @Override
    public void set(String key, Object value, Duration ttl) {
        try {
            String json = objectMapper.writeValueAsString(value);
            memcachedClient.set(key, resolveTtlSeconds(ttl), json);
        } catch (Exception exception) {
            logger.warn("[缓存写入失败] key: {}, 值类型: {}, errorMessage: {}",
                    key, value == null ? "null" : value.getClass().getName(),
                    exception.getMessage());
        }
    }

    /**
     * 仅当键不存在时写入缓存。
     *
     * @param key 缓存键
     * @param value 缓存值
     * @param ttl 过期时间；为 {@code null} 时使用配置的默认值
     * @return true 写入成功，false 键已存在或写入失败
     */
    @Override
    public boolean add(String key, Object value, Duration ttl) {
        try {
            String json = objectMapper.writeValueAsString(value);
            return memcachedClient.add(key, resolveTtlSeconds(ttl), json);
        } catch (Exception exception) {
            logger.warn("[缓存 add 失败] key: {}, 值类型: {}, errorMessage: {}",
                    key, value == null ? "null" : value.getClass().getName(),
                    exception.getMessage());
            return false;
        }
    }

    /**
     * 删除缓存键。
     *
     * @param key 缓存键
     */
    @Override
    public void delete(String key) {
        try {
            memcachedClient.delete(key);
        } catch (Exception exception) {
            // 删除失败不回滚主业务：TTL 与下次回源仍能最终修复缓存。
            logger.error("[缓存删除失败] key: {}, errorMessage: {}", key, exception.getMessage(), exception);
        }
    }

    /**
     * 读缓存，未命中时回源并回填。
     *
     * @param key 缓存键
     * @param type 值类型
     * @param ttl 回填时的过期时间；为 {@code null} 时使用配置的默认值
     * @param loader 回源函数
     * @param <T> 值类型
     * @return 缓存值或回源结果
     */
    @Override
    public <T> T getOrLoad(String key, Class<T> type, Duration ttl, Supplier<T> loader) {
        Optional<T> cached = get(key, type);
        if (cached.isPresent()) {
            return cached.get();
        }
        T loaded = loader.get();
        // loader 返回 null 时不回填：避免把「不存在」当作有效值缓存；
        // 否则后续查询会拿到空值而不是重新回源。
        if (loaded != null) {
            set(key, loaded, ttl);
        }
        return loaded;
    }

    /**
     * 把 {@link Duration} 换算为 Memcached 需要的秒数。
     *
     * @param ttl 过期时间，可为 {@code null}
     * @return 秒数；Memcached 约定 0 表示永不过期
     */
    private int resolveTtlSeconds(Duration ttl) {
        Duration effective = ttl == null ? properties.getDefaultTtl() : ttl;
        if (effective == null || effective.isNegative() || effective.isZero()) {
            return 0;
        }
        long seconds = effective.toSeconds();
        // Memcached 的过期时间上限是 30 天（相对时间语义），超出会被当作绝对时间戳。
        // 这里截断到上限，避免业务传入长 TTL 时出现「立即过期」的诡异行为。
        long capped = Math.min(seconds, Duration.ofDays(30).toSeconds());
        return (int) capped;
    }
}
