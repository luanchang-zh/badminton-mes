package com.badminton.mes.common.cache;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 空缓存实现：所有读操作视为未命中，所有写操作静默丢弃。
 *
 * <p>用于 {@code mes.cache.memcached.enabled=false}（默认）的场景。
 * 行为等价于「没有缓存」，因此接入缓存前后的业务语义完全一致——
 * 这正是 Feature Flag 默认关闭策略能保证既有测试全绿的原因。
 *
 * <p>本类是无状态的，可安全地被多线程共享。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
public class NoOpMemcachedCacheClient implements MemcachedCacheClient {

    /**
     * 永远返回未命中。
     *
     * @param key 缓存键
     * @param type 值类型
     * @param <T> 值类型
     * @return 恒为 {@link Optional#empty()}
     */
    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        return Optional.empty();
    }

    /**
     * 空操作：丢弃写入。
     *
     * @param key 缓存键
     * @param value 缓存值
     * @param ttl 过期时间
     */
    @Override
    public void set(String key, Object value, Duration ttl) {
        // 无缓存时不写入任何内容，调用方不感知。
    }

    /**
     * 空操作：始终报告写入失败，因为没有任何值真正被缓存。
     *
     * <p>返回 {@code false} 而非 {@code true}：调用方若依赖「add 成功」来做
     * 并发互斥（如防止重复初始化），在无缓存场景下应得到「未抢到」的保守结果，
     * 从而回退到数据库唯一约束等真实兜底手段。
     *
     * @param key 缓存键
     * @param value 缓存值
     * @param ttl 过期时间
     * @return 恒为 {@code false}
     */
    @Override
    public boolean add(String key, Object value, Duration ttl) {
        return false;
    }

    /**
     * 空操作：无需删除。
     *
     * @param key 缓存键
     */
    @Override
    public void delete(String key) {
        // 无缓存时无内容可删。
    }

    /**
     * 直接回源：每次都调用 loader，等价于无缓存。
     *
     * @param key 缓存键
     * @param type 值类型
     * @param ttl 过期时间
     * @param loader 回源函数
     * @param <T> 值类型
     * @return loader 的原始返回值，包括 {@code null}
     */
    @Override
    public <T> T getOrLoad(String key, Class<T> type, Duration ttl, Supplier<T> loader) {
        return loader.get();
    }
}
