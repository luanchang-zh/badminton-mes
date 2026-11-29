package com.badminton.mes.common.cache;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Memcached 缓存客户端抽象。
 *
 * <p><b>为什么定义接口而非直接用 XMemcached 的 MemcachedClient：</b>
 * 缓存是弱依赖，实现需要处理连接失败、超时、序列化异常并全部降级为「未命中」。
 * 把这些细节收在实现内部，业务模块只依赖本接口，关闭缓存时切换到
 * {@link NoOpMemcachedCacheClient} 即可，调用方一行不改。
 *
 * <p><b>降级约定：</b>所有读方法在缓存不可用时必须返回 {@link Optional#empty()}，
 * 所有写方法必须静默失败，绝不向上抛异常打断主业务——这与项目里
 * {@code WorkOrderCache} 的既有约定一致。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
public interface MemcachedCacheClient {

    /**
     * 读取缓存值。
     *
     * @param key 缓存键
     * @param type 值类型，用于反序列化
     * @param <T> 值类型
     * @return 命中时返回值，未命中或缓存不可用时返回空
     */
    <T> Optional<T> get(String key, Class<T> type);

    /**
     * 写入缓存，键已存在时覆盖。
     *
     * @param key 缓存键
     * @param value 缓存值
     * @param ttl 过期时间；为 {@code null} 时使用配置的默认 TTL
     */
    void set(String key, Object value, Duration ttl);

    /**
     * 仅当键不存在时写入缓存。
     *
     * <p>对应 Memcached 的 {@code add} 语义：键已存在时不覆盖，用于生成类场景
     * （例如防止并发重复初始化同一份缓存）。
     *
     * @param key 缓存键
     * @param value 缓存值
     * @param ttl 过期时间；为 {@code null} 时使用配置的默认 TTL
     * @return true 写入成功，false 键已存在或写入失败
     */
    boolean add(String key, Object value, Duration ttl);

    /**
     * 删除缓存键。
     *
     * @param key 缓存键
     */
    void delete(String key);

    /**
     * 读缓存，未命中时回源并回填。
     *
     * <p>回填与返回值的差异：若 loader 返回 {@code null}，不回填缓存（避免缓存穿透时
     * 把 null 写成有效值），但仍原样返回 {@code null}。
     *
     * @param key 缓存键
     * @param type 值类型
     * @param ttl 回填时的过期时间；为 {@code null} 时使用配置的默认 TTL
     * @param loader 回源函数，未命中时调用
     * @param <T> 值类型
     * @return 缓存值或回源结果
     */
    <T> T getOrLoad(String key, Class<T> type, Duration ttl, Supplier<T> loader);
}
