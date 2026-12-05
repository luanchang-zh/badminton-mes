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
 * <p><b>降级原则：缓存是弱依赖。</b>读取失败、写入失败、超时、序列化异常一律
 * 记录日志后按「未命中」或「静默失败」处理，绝不向上抛异常打断主业务——
 * 这与项目里 {@code WorkOrderCache} 的既有约定一致。
 *
 * <p><b>为什么缓存异常不能上抛：</b>缓存的作用是提升性能，一旦它成为新的
 * 故障点，可用性反而比不用缓存更差。因此这里把「缓存不可用」等同于
 * 「缓存未命中」，业务回源数据库仍然正确。
 *
 * <p><b>TTL 语义：</b>Memcached 的过期时间以秒为单位。传入 {@code null} 时使用
 * 配置的默认值；传入非正值时按「永不过期」处理（Memcached 约定 0 为永久），
 * 但业务层不应依赖永久缓存，避免数据长期不一致。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
public class XMemcachedCacheClient implements MemcachedCacheClient {

    private static final Logger logger = LoggerFactory.getLogger(XMemcachedCacheClient.class);

    /** Memcached 客户端，连接池与超时由配置类在创建时设定。 */
    private final MemcachedClient memcachedClient;

    /** 配置项，用于取默认 TTL。 */
    private final MemcachedProperties properties;

    /**
     * 构造真实缓存客户端。
     *
     * @param memcachedClient 已配置好的 XMemcached 客户端
     * @param properties      缓存配置
     */
    public XMemcachedCacheClient(MemcachedClient memcachedClient, MemcachedProperties properties) {
        this.memcachedClient = memcachedClient;
        this.properties = properties;
    }

    /**
     * 读取缓存值。
     *
     * <p>XMemcached 的 {@code get} 直接返回反序列化后的对象，这里做类型校验：
     * 若实际类型与期望类型不符（例如缓存了旧版本结构），按未命中处理并删除脏键，
     * 避免调用方拿到错误的类型引发 {@code ClassCastException}。
     *
     * @param key 缓存键
     * @param type 值类型
     * @param <T> 值类型
     * @return 命中时返回值，未命中或缓存不可用时返回空
     */
    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        try {
            Object cached = memcachedClient.get(key);
            if (cached == null) {
                return Optional.empty();
            }
            if (!type.isInstance(cached)) {
                // 类型不符通常意味着缓存结构与代码版本不匹配，删掉让下次回源重建。
                logger.warn("[缓存类型不匹配] key: {}, 期望: {}, 实际: {}，已删除该键",
                        key, type.getName(), cached.getClass().getName());
                delete(key);
                return Optional.empty();
            }
            return Optional.of(type.cast(cached));
        } catch (Exception exception) {
            logger.warn("[缓存读取失败] key: {}, errorMessage: {}", key, exception.getMessage());
            return Optional.empty();
        }
    }

    /**
     * 写入缓存，键已存在时覆盖。
     *
     * @param key 缓存键
     * @param value 缓存值
     * @param ttl 过期时间；为 {@code null} 时使用配置的默认值
     */
    @Override
    public void set(String key, Object value, Duration ttl) {
        try {
            memcachedClient.set(key, resolveTtlSeconds(ttl), value);
        } catch (Exception exception) {
            logger.warn("[缓存写入失败] key: {}, errorMessage: {}", key, exception.getMessage());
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
            return memcachedClient.add(key, resolveTtlSeconds(ttl), value);
        } catch (Exception exception) {
            logger.warn("[缓存 add 失败] key: {}, errorMessage: {}", key, exception.getMessage());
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
